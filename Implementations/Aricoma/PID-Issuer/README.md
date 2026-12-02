# Aricoma PID Issuer (WE BUILD WP4 – PID/EBWOID)

Source code of the PID issuer operated by ARICOMA as part of the EUDIW-CZ demo stack and used in the
WE BUILD WP4 PID/EBWOID pilots. The live instance issues the PID over OpenID4VCI 1.0 in two formats:

| Credential configuration          | Format                   |
|-----------------------------------|--------------------------|
| `eu.europa.ec.eudi.pid_vc_sd_jwt` | SD-JWT VC (`dc+sd-jwt`)  |
| `eu.europa.ec.eudi.pid_mso_mdoc`  | ISO mdoc (`mso_mdoc`)    |

Live instance:

| What                          | URL                                                                        |
|-------------------------------|----------------------------------------------------------------------------|
| Credential issuer             | `https://lsps.demo.eudiw.cz/pid-issuer`                                    |
| Issuer metadata               | https://lsps.demo.eudiw.cz/.well-known/openid-credential-issuer/pid-issuer |
| Authorization server          | `https://lsps.demo.eudiw.cz/pid-issuer-as`                                 |
| Credential offer (web UI)     | https://lsps.demo.eudiw.cz/pid-issuer/issuer/credentialsOffer/generate     |

## Source code

The source code is in [`aricoma-pid-issuer-src.zip`](aricoma-pid-issuer-src.zip). It unpacks into
`aricoma-pid-issuer/`, whose `README.md` describes the changes against upstream, the configuration and the build.

- Fork of the EUDI Wallet reference implementation
  [eu-digital-identity-wallet/eudi-srv-pid-issuer](https://github.com/eu-digital-identity-wallet/eudi-srv-pid-issuer),
  upstream release v0.8.0, modified by ARICOMA. Licensed under the Apache License 2.0 (`LICENSE` in the archive).
- Snapshot of ARICOMA's internal repository at commit `4b4d0d6f510559ac85647d2709070e59f8df2d18`
  (version `0.0.10-SNAPSHOT`), without git history. Deployment-specific settings (keys, credentials, CI pipeline)
  are not included; the bundled keystores are the upstream sample/test keys.
- SHA-256 of the archive: `10e2f3f642ad2b15137b68a5260bb9e1de8df030abdce6d9b74218aa10dcdb12`

Build:

```bash
unzip aricoma-pid-issuer-src.zip
cd aricoma-pid-issuer
./gradlew build                 # compile + tests (Java 17 toolchain, auto-provisioned)
./gradlew bootJar -x test       # build/libs/issuer.jar
docker build -t aricoma-pid-issuer .
```
