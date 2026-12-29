# open-rcs (CandyOS test app)

The client from [open-rcs](https://github.com/Raidenplays/open-rcs) (Apache-2.0, `LICENSE`),
vendored as a privileged CandyOS system app so it can sign in to RCS with the SIM. See
`FINDINGS.md` (from the open-rcs repo) for the research behind it.

It answers one question: **will the carrier/Google RCS server give an independent client a
real configuration?** Tap *Run provisioning*; the result says which step it reached:

1. Google's RCS config server (`rcs-acs-mcc<MCC>.jibe.google.com`) - reachable?
2. The carrier's SIM sign-in server (BSF) - did GBA bootstrap complete?
3. The config after SIM sign-in - a real config (**PROVISIONED**), an attestation demand
   (Google's approved-app gate, which this project won't fake), or nothing.

CandyOS changes from upstream `client/` @ 2dc0045:
- Uses mobile data, or the current network (Wi-Fi) when there is none, so it also works on a
  phone the carrier won't let on its network (e.g. an IMEI the carrier hasn't approved): the
  SIM sign-in itself needs only the SIM.
- Reports the step reached and a plain explanation; still prints no identifiers.
- Builds with Soong as a privileged app; `READ_PRIVILEGED_PHONE_STATE` and
  `MODIFY_PHONE_STATE` whitelisted in `candyos/privapp-permissions-openrcs.xml`.

This is provisioning only; RCS messaging itself (IMS/SIP registration, chat, groups) would
come after a real config, and would then be wired into CandyOS Messaging.
