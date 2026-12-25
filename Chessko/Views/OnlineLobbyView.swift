import SwiftUI

// MARK: - Lobi igre preko interneta
//
// Prikazuje se unutar `OnlineGameView` dok ne postoji partija (stanja idle,
// connecting, lobby, inviting, invited). Sve odluke donosi `OnlineViewModel`;
// ovde se samo crta i prosleđuju radnje. `state == .idle` dok je ekran otvoren
// znači „povezujem" (kontrolor, tačka 1).

struct OnlineLobbyView: View {
    var vm: OnlineViewModel
    /// `false` kad uređaj nema mrežu (`NWPathMonitor` u `OnlineGameView`).
    var hasNetwork: Bool = true

    @State private var friendInput = ""
    @FocusState private var friendFocused: Bool
    @Environment(\.dynamicTypeSize) private var typeSize

    private var isConnected: Bool {
        switch vm.state {
        case .lobby, .inviting, .invited: return true
        default: return false
        }
    }

    private var isInviting: Bool {
        if case .inviting = vm.state { return true }
        return false
    }

    private var connectionText: String? {
        if vm.updateRequired { return Loc("Za igru preko interneta potrebna je novija verzija aplikacije.") }
        if !hasNetwork && !isConnected { return Loc("Nema veze sa internetom.") }
        if !isConnected { return Loc("Povezujem…") }
        return nil
    }

    private var invitedCode: String? {
        if case .invited(let from, _) = vm.state { return from }
        return nil
    }

    private var invitedClockLabel: String {
        if case .invited(_, let clock?) = vm.state { return OnlineViewModel.clockLabel(clock) }
        return Loc("Bez sata")
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    myCodeSection
                    DS.line.frame(height: 1)
                        .padding(.bottom, 20)
                    inviteSection
                        .id("invite")
                    feedback
                        .id("feedback")
                }
                .frame(maxWidth: 480)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 20)
                .padding(.top, 10)
                .padding(.bottom, DS.Space.l)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDismissesKeyboard(.interactively)
            // Tastatura ne sme da pokrije polje ni „Pozovi": kad stigne, oba se dovedu
            // iznad nje.
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardDidShowNotification)) { _ in
                guard friendFocused else { return }
                withAnimation { proxy.scrollTo("invite", anchor: .bottom) }
            }
            .onChange(of: vm.notice) { _, notice in
                guard notice != nil else { return }
                withAnimation { proxy.scrollTo("feedback", anchor: .bottom) }
            }
        }
        .task(id: vm.notice) {
            guard vm.notice != nil else { return }
            try? await Task.sleep(for: .seconds(4))
            if !Task.isCancelled { vm.notice = nil }
        }
        .alert(
            LocF("Kod %@ te poziva na partiju", OnlineCode.format(invitedCode ?? "")),
            isPresented: Binding(get: { invitedCode != nil }, set: { _ in })
        ) {
            Button(Loc("Prihvati")) { vm.accept() }
            Button(Loc("Odbij"), role: .cancel) { vm.decline() }
        } message: {
            Text(LocF("Partija: %@", invitedClockLabel))
        }
    }

    // MARK: Tvoj kod

    private var myCodeSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(Loc("Tvoj kod"))
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
            // Najveći tekst na ekranu: jedan red, smanjuje se umesto da se lomi.
            Text(OnlineCode.format(vm.myCode))
                .font(.dsLatinSerif(60, relativeTo: .largeTitle))
                .foregroundStyle(DS.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.3)
                .textSelection(.enabled)
                .speechSpellsOutCharacters()
                .accessibilityIdentifier("online.myCode")
                .padding(.top, 4)

            codeButtons
                .padding(.top, 18)

            Button(Loc("Novi kod")) { vm.newCode() }
                .buttonStyle(DSTextButtonStyle())
                .padding(.top, 6)
                .padding(.bottom, 8)
        }
    }

    private var codeButtons: some View {
        // Uz veliki tekst jedno ispod drugog, da natpisi ostanu celi.
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(spacing: DS.Space.s))
            : AnyLayout(HStackLayout(spacing: 10))
        return layout {
            Button {
                UIPasteboard.general.string = OnlineCode.format(vm.myCode)
                Haptics.impact(.light)
            } label: {
                DSButtonLabel(title: Loc("Kopiraj"), icon: "kopiraj")
            }
            .buttonStyle(DSSecondaryButtonStyle())

            ShareLink(item: OnlineCode.format(vm.myCode)) {
                DSButtonLabel(title: Loc("Podeli kod"), icon: "podeli")
            }
            .buttonStyle(DSSecondaryButtonStyle())
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    // MARK: Kod prijatelja

    private var inviteSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(Loc("Pozovi prijatelja"))
                .font(.dsTitle)
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
                .padding(.bottom, DS.Space.m)

            if isInviting {
                HStack(spacing: DS.Space.s) {
                    ProgressView()
                    Text(Loc("Čekam da prijatelj prihvati…"))
                        .font(.dsBody)
                        .foregroundStyle(DS.ink)
                }
                .frame(maxWidth: .infinity, minHeight: 56)
                .padding(.bottom, DS.Space.m)

                Button(Loc("Otkaži")) { vm.cancelInvite() }
                    .buttonStyle(DSSecondaryButtonStyle())
            } else {
                Text(Loc("Kod prijatelja"))
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                    .accessibilityHidden(true)
                friendField
                    .padding(.top, 7)
                    .padding(.bottom, 18)

                clockPicker
                    .padding(.bottom, 22)

                Button {
                    invite()
                } label: {
                    Text(Loc("Pozovi"))
                        .font(.dsHeading)
                        .frame(minHeight: 38)
                }
                .buttonStyle(DSPrimaryButtonStyle())
                .disabled(!isConnected || friendInput.isEmpty)
                .opacity(isConnected && !friendInput.isEmpty ? 1 : 0.38)
            }
        }
    }

    private var friendField: some View {
        TextField("", text: $friendInput, prompt: Text(verbatim: "K7M-4QX").foregroundStyle(DS.inkMuted.opacity(0.6)))
            .font(.dsLatinSerif(25, relativeTo: .title2))
            .foregroundStyle(DS.ink)
            .textInputAutocapitalization(.characters)
            .autocorrectionDisabled()
            .keyboardType(.asciiCapable)
            .padding(.horizontal, DS.Space.l)
            .frame(minHeight: 56)
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(DS.inkMuted, lineWidth: 1.5))
            .contentShape(Rectangle())
            .focused($friendFocused)
            .onTapGesture { friendFocused = true }
            .onChange(of: friendInput) { _, newValue in
                let formatted = Self.formatInput(newValue)
                if formatted != newValue { friendInput = formatted }
            }
            .accessibilityLabel(Loc("Kod prijatelja"))
            .accessibilityIdentifier("online.friendCode")
            .submitLabel(.go)
            .onSubmit(invite)
    }

    private var clockPicker: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(Loc("Vreme"))
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
            let layout = typeSize.isAccessibilitySize
                ? AnyLayout(VStackLayout(spacing: DS.Space.xs))
                : AnyLayout(HStackLayout(spacing: DS.Space.xs))
            layout {
                clockOption("3+2", stored: "3+2")
                clockOption("10+5", stored: "10+5")
                clockOption(Loc("Bez sata"), stored: "none")
            }
            .fixedSize(horizontal: false, vertical: true)
            .padding(4)
            .background(DS.surface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private func clockOption(_ title: String, stored: String) -> some View {
        let isSelected = OnlineViewModel.storedValue(for: vm.selectedClock) == stored
        return Button {
            vm.selectedClock = OnlineViewModel.clock(fromStored: stored)
        } label: {
            Text(title)
                .font(.dsBody.weight(.semibold))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .foregroundStyle(isSelected ? DS.onAccent : DS.ink)
                .padding(.horizontal, DS.Space.xs)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(isSelected ? DS.accent : Color.clear,
                            in: RoundedRectangle(cornerRadius: 11, style: .continuous))
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func invite() {
        guard isConnected else { return }
        vm.invite(friendInput)
    }

    /// Velika slova, samo znaci azbuke koda, najvise 6, crtica posle trećeg.
    static func formatInput(_ input: String) -> String {
        let raw = String(input.uppercased().filter { OnlineCode.alphabet.contains($0) }.prefix(OnlineCode.length))
        guard raw.count > 3 else { return raw }
        return raw.prefix(3) + "-" + raw.dropFirst(3)
    }

    // MARK: Trake

    @ViewBuilder
    private var feedback: some View {
        if let text = connectionText {
            HStack(spacing: DS.Space.s) {
                if hasNetwork && !vm.updateRequired { ProgressView() }
                Text(text)
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                    .multilineTextAlignment(.center)
                    .accessibilityIdentifier("online.status")
            }
            .frame(maxWidth: .infinity)
            .padding(.top, DS.Space.l)
        }
        if let notice = vm.notice {
            Text(OnlineNoticeText.text(for: notice))
                .font(.dsBody)
                .foregroundStyle(DS.ink)
                .multilineTextAlignment(.center)
                .padding(DS.Space.m)
                .frame(maxWidth: .infinity)
                .background(DS.fill, in: RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous))
                .padding(.top, DS.Space.l)
        }
    }
}

// MARK: - Tekstovi obaveštenja

enum OnlineNoticeText {
    /// `codeTaken` mašina ne emituje (tiho se rešava), ali tekst postoji da
    /// `switch` bude iscrpan.
    @MainActor
    static func text(for notice: OnlineNotice) -> String {
        switch notice {
        case .offline:        return Loc("Prijatelj trenutno nije dostupan. Neka otvori „Igraj preko interneta“.")
        case .busy:           return Loc("Prijatelj je već u partiji.")
        case .selfCode:       return Loc("To je tvoj kod.")
        case .rateLimited:    return Loc("Previše poziva, pokušaj za minut.")
        case .badCode:        return Loc("Neispravan kod.")
        case .declined:       return Loc("Prijatelj je odbio poziv.")
        case .inviteCancelled: return Loc("Poziv je otkazan.")
        case .drawDeclined:   return Loc("Prijatelj je odbio remi.")
        case .codeTaken:      return ""
        case .needsUpdate:    return Loc("Prijatelj treba da ažurira aplikaciju za igru na vreme.")
        }
    }
}
