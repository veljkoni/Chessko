// Mreža koja igra kao čovek (Maia-2, CSSLab, MIT). Isti račun kao
// `Chessko/Logic/HumanNet.swift`; oblik datoteke: `build_human_engine.py`.

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <jni.h>
#include <vector>

namespace {

constexpr int W = 1024, N = 8, HEADS = 16, HEAD = W / HEADS;
using Vec = std::vector<float>;

struct Matrix { int rows, cols; const uint8_t *scale, *bias; const int8_t *q; };

float at(const uint8_t *p, int i) { float v; std::memcpy(&v, p + i * 4, 4); return v; }

struct Net {
  Matrix conv[12], patch, block[2][5], head;
  const uint8_t *norms, *position, *elo;

  bool open(const uint8_t *data, size_t size) {
    if (size < 8 || std::memcmp(data, "MAI1", 4) != 0) return false;
    uint32_t count; std::memcpy(&count, data + 4, 4);
    size_t pos = 8 + count * 2;
    auto take = [&](size_t floats) { auto p = data + pos; pos += floats * 4; return p; };
    auto matrix = [&](int rows, int cols) {
      Matrix m{rows, cols, take(rows), take(rows), nullptr};
      m.q = reinterpret_cast<const int8_t *>(data + pos);
      pos += (size_t(rows) * cols + 3) / 4 * 4;
      return m;
    };
    if (count != 1880) return false;
    norms = take(7 * 2 * W); position = take(N * W); elo = take(11 * 128);
    conv[0] = matrix(256, 18 * 9);
    for (int i = 1; i <= 10; i++) conv[i] = matrix(256, 256 * 9);
    conv[11] = matrix(N, 256 * 9);
    patch = matrix(W, 64);
    for (auto &b : block) { b[0] = matrix(3 * W, W); b[1] = matrix(W, 256); for (int i = 2; i < 5; i++) b[i] = matrix(W, W); }
    head = matrix(int(count), W);
    return pos == size;
  }
};

// izlaz[rows × n] = W · ulaz[cols × n] + pomeraj
Vec multiply(const Matrix &m, const Vec &x, int n) {
  Vec out(size_t(m.rows) * n);
  for (int r = 0; r < m.rows; r++) {
    float *o = &out[size_t(r) * n];
    const int8_t *q = m.q + size_t(r) * m.cols;
    for (int c = 0; c < m.cols; c++) {
      if (!q[c]) continue;
      const float w = q[c], *v = &x[size_t(c) * n];
      for (int i = 0; i < n; i++) o[i] += w * v[i];
    }
    const float s = at(m.scale, r), b = at(m.bias, r);
    for (int i = 0; i < n; i++) o[i] = o[i] * s + b;
  }
  return out;
}

Vec convolve(const Matrix &m, const Vec &x) {
  Vec p(size_t(m.cols) * 64);
  for (int c = 0; c < m.cols / 9; c++)
    for (int dy = 0; dy < 3; dy++)
      for (int dx = 0; dx < 3; dx++)
        for (int r = std::max(0, 1 - dy); r < std::min(8, 9 - dy); r++)
          for (int f = std::max(0, 1 - dx); f < std::min(8, 9 - dx); f++)
            p[(c * 9 + dy * 3 + dx) * 64 + r * 8 + f] = x[c * 64 + (r + dy - 1) * 8 + f + dx - 1];
  return multiply(m, p, 64);
}

void relu(Vec &x) { for (auto &v : x) v = std::max(v, 0.f); }
void add(Vec &x, const Vec &y) { for (size_t i = 0; i < x.size(); i++) x[i] += y[i]; }

Vec transpose(const Vec &x, int rows, int cols) {
  Vec o(x.size());
  for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) o[size_t(c) * rows + r] = x[size_t(r) * cols + c];
  return o;
}

// Redovi su žetoni; množenje traži kolone, pa se tablica okrene i vrati.
Vec linear(const Matrix &m, const Vec &x, int n) {
  return transpose(multiply(m, transpose(x, n, m.cols), n), m.rows, n);
}

Vec normalize(const Net &net, int index, Vec x, int n) {
  const uint8_t *w = net.norms + size_t(index) * 2 * W * 4;
  for (int r = 0; r < n; r++) {
    float *v = &x[size_t(r) * W], mean = 0, var = 0;
    for (int i = 0; i < W; i++) mean += v[i];
    mean /= W;
    for (int i = 0; i < W; i++) { v[i] -= mean; var += v[i] * v[i]; }
    const float inv = 1 / std::sqrt(var / W + 1e-5f);
    for (int i = 0; i < W; i++) v[i] = v[i] * inv * at(w, i) + at(w, W + i);
  }
  return x;
}

Vec run(const Net &net, const Vec &planes, int mine, int theirs) {
  Vec h = convolve(net.conv[0], planes);
  relu(h);
  for (int i = 0; i < 5; i++) {
    Vec y = convolve(net.conv[2 * i + 1], h);
    relu(y);
    y = convolve(net.conv[2 * i + 2], y);
    add(h, y);
    relu(h);
  }
  h = convolve(net.conv[11], h);
  Vec t = normalize(net, 0, linear(net.patch, h, N), N);
  for (int i = 0; i < N * W; i++) t[i] += at(net.position, i);
  Vec rating(256);
  for (int i = 0; i < 128; i++) {
    rating[i] = at(net.elo, mine * 128 + i);
    rating[128 + i] = at(net.elo, theirs * 128 + i);
  }

  for (int b = 0; b < 2; b++) {
    const Matrix *m = net.block[b];
    const Vec qkv = linear(m[0], normalize(net, 1 + 2 * b, t, N), N), shift = linear(m[1], rating, 1);
    Vec mixed(N * W);
    for (int d = 0; d < HEADS; d++) {
      auto row = [&](int part, int token) { return &qkv[size_t(token) * 3 * W + part * W + d * HEAD]; };
      for (int i = 0; i < N; i++) {
        float score[N], top = -1e30f, sum = 0;
        for (int j = 0; j < N; j++) {
          const float *q = row(0, i), *k = row(1, j), *s = &shift[d * HEAD];
          float v = 0;
          for (int e = 0; e < HEAD; e++) v += (q[e] + s[e]) * k[e];
          score[j] = v / 8;
          top = std::max(top, score[j]);
        }
        for (float &v : score) { v = std::exp(v - top); sum += v; }
        for (int j = 0; j < N; j++) {
          const float a = score[j] / sum, *v = row(2, j);
          for (int e = 0; e < HEAD; e++) mixed[i * W + d * HEAD + e] += a * v[e];
        }
      }
    }
    add(t, linear(m[2], mixed, N));
    Vec inner = linear(m[3], normalize(net, 2 + 2 * b, t, N), N);
    for (auto &v : inner) v = 0.5f * v * (1 + std::erf(v / std::sqrt(2.f)));
    add(t, linear(m[4], inner, N));
  }

  t = normalize(net, 5, t, N);
  Vec mean(W);
  for (int i = 0; i < N; i++) for (int k = 0; k < W; k++) mean[k] += t[i * W + k] / N;
  return multiply(net.head, normalize(net, 6, mean, 1), 1);
}

}  // namespace

/// `weights` je direktan bafer nad `human.bin`. Vraća 1880 ocena ili `null`.
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_veljkoni_chessko_logic_HumanNet_run(JNIEnv *env, jobject, jobject weights, jfloatArray input, jint mine, jint theirs) {
  auto data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(weights));
  Net net;
  if (!data || !net.open(data, size_t(env->GetDirectBufferCapacity(weights)))) return nullptr;
  if (env->GetArrayLength(input) != 18 * 64 || mine < 0 || mine > 10 || theirs < 0 || theirs > 10) return nullptr;
  Vec x(18 * 64);
  env->GetFloatArrayRegion(input, 0, 18 * 64, x.data());
  const Vec out = run(net, x, mine, theirs);
  jfloatArray result = env->NewFloatArray(jsize(out.size()));
  if (result) env->SetFloatArrayRegion(result, 0, jsize(out.size()), out.data());
  return result;
}
