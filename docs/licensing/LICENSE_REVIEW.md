# TindaTrack license proposal and source obligations

2026-11-28. **GPLv2-only adopted for TindaTrack's own application code.**

The owner approved project-local implementation, chose an open-source release
with source supplied, and accepted internet access during initial setup. The owner
approved the proposed license. The root LICENSE and Maven metadata now state
GPLv2-only for TindaTrack's own code. The proposal remains as historical review
evidence; it is not the active license file.

## Compatibility assessment

GPLv2-only is suitable for TindaTrack's own Java application with the reviewed
Java dependencies under their existing permissions. **The complete existing
Windows installer is not all GPLv2-only and is not cleared for redistribution.**
Application-license compatibility and permission to redistribute a particular
vendor binary are separate questions.

| Component | Compatibility and obligations |
| --- | --- |
| Connector/J 9.7.0 | Actual JAR LICENSE: GPLv2, additional permissions, Universal FOSS Exception 1.0. The proposed GPLv2 application route is supported; other qualifying FOSS licenses can also be possible. Preserve the complete LICENSE and supply required matching driver source. The document discusses c3p0 interfaces but explicitly says c3p0 code is not included; it is not another packaged runtime dependency. |
| protobuf-java 4.31.1 | BSD-3-Clause permits combination with GPLv2 code. Preserve Google's copyright, conditions and disclaimer. The current JAR lacks a standalone notice, so stage one separately. |
| OpenJFX 21.0.12 base, graphics, controls, fxml | GPLv2 with Classpath exception supports the application. Matching official SDK inspected: 14 legal files for the four shipped modules; all 53 compared DLLs match the image. Retain exceptions, graphics JPEG/Mesa notices and required corresponding source. Media/web/swing are not shipped. Microsoft DLL provenance is not a downstream redistribution grant. |
| Temurin/OpenJDK 21.0.10 and jpackage helpers | GPLv2/Classpath and assembly permissions support the application. Retain the runtime legal directories, Temurin NOTICE and applicable helper notices; supply required matching source, vendor patches and build information. Apache-licensed independent modules remain under the vendor's exceptions/arrangement; do not copy their code into plain-GPLv2 application files. |
| MySQL Community 8.4.13.1 ZIP | Separate server process, GPLv2 with Oracle's additional linking permission. No conflict identified with the proposed separation. Exact ZIP's full LICENSE inspected; it retains an 8.4.13 heading. Preserve the whole document and its third-party terms, and supply required exact corresponding source. Do not relabel every internal component GPLv2. |
| WiX 3.14.1 | Keep covered installer code separate under MS-RL. MS-RL is not a license for merging WiX code into a plain-GPLv2 application. WiX's published clarification permits generated installers containing independently licensed software. Retain WiX notices and provide covered files' source under MS-RL, including embedded custom-action DLLs. The whole application does not become MS-RL. |
| Microsoft runtime DLLs | Proprietary files; do not claim they are relicensed by GPLv2. Owner has only VS Code; redistribution entitlement is unestablished. Existing preview contains vendor-supplied Microsoft DLLs and must not be treated as a cleared release. The approved next design excludes these files from our distribution and acquires the prerequisite directly from Microsoft on the destination computer. |
| JUnit/build tools | JUnit is test scope (cached POM: EPL-2.0), not an installer runtime dependency. The audited app directory contains only TindaTrack, Connector/J and protobuf JARs. Do not distribute compiled test suites, their dependency JARs or development tools under this assessment. Review any future change in shipped scope. |

This finding depends on retaining the existing vendor permissions and separating
components as described. It does not mean every license in a vendor's notice is
compatible with bare GPLv2 in a different combination. New dependencies and copied
third-party source require a fresh check.

Primary references: [Oracle distribution policy](https://www.mysql.com/about/legal/licensing/oem/),
[Universal FOSS Exception](https://oss.oracle.com/licenses/universal-foss-exception/),
[OpenJFX licensing](https://openjfx.io/),
[protobuf v31.1 LICENSE](https://raw.githubusercontent.com/protocolbuffers/protobuf/v31.1/LICENSE),
[WiX generated-package clarification](https://docs.firegiant.com/wix/#source-code-license).
Exact payload hashes and comparisons are in the
[audit evidence](../testing/day7-task5-license-evidence.json).

## Source and redistribution obligations

1. Recipients may run, study, modify and redistribute TindaTrack, including selling
   copies or support. GPLv2 is not a noncommercial-use restriction.
2. Keep copyright and warranty notices and supply GPLv2. Distributed derivative
   versions of TindaTrack must stay under GPLv2 without additional restrictions
   removing the recipients' rights. Mark modifications/dates and provide visible
   copyright, warranty and license information where the license requires it.
3. Provide complete corresponding machine-readable source for the actual binary
   release: Java, FXML, CSS, relevant interface definitions, schema definitions,
   and scripts controlling compilation and installation. Include the setup helper
   and packaging changes. A different development snapshot is insufficient.
4. Use GPLv2 section 3(a): make exact source available alongside binaries with
   equivalent access at the same release location. Accompany offline binary
   distributions with their source. A generic upstream homepage link is not the
   chosen fulfillment method. A written offer is a separate route with obligations
   lasting at least three years; do not add one casually or assume another
   distributor's offer automatically covers us.
5. TindaTrack's Java source alone does not satisfy source duties for bundled
   MySQL, Connector/J, Java/JavaFX or installer components. Supply their required
   matching sources, patches, license texts and notices under their own terms.
   Preserve the permitted exceptions; do not relicense third-party code.
6. Private use/modification does not require publishing every change. GPLv2 does
   not impose an AGPL-style network-use publication duty. Distribution triggers
   the relevant source-delivery obligations.
7. Store inventory, customer/credit/payment rows, backups, passwords and local
   connection settings are not required application source. Exclude them from
   both installers and public source archives. Schema definitions are different
   from the private rows stored by the application.

Prepare the source release from an explicit allowlist, not a copy of the project
folder. Include required source/build files and safe examples; exclude private
configuration, target/dist caches, private-import and uploaded actual-store PDFs
or other business documents. Check the final source archive as well as the EXE.

These points summarize GPLv2 sections 1-3, 6 and its warranty provisions. The
proposal uses the GPLv2 text from the installed OpenJDK legal file, ending before
its separate Classpath exception. No new Classpath exception is proposed for
TindaTrack itself; dependencies keep their existing exceptions. The upstream
license's example about applying a license is not this project's grant: the
proposal's application notice explicitly selects version 2 only. Reference:
[GNU GPLv2](https://www.gnu.org/licenses/old-licenses/gpl-2.0.html).

## Approved Microsoft prerequisite direction

Microsoft's [redistribution guidance](https://learn.microsoft.com/en-us/cpp/windows/redistributing-visual-cpp-files)
limits redistribution to appropriately licensed Visual Studio users. VS Code
does not establish that entitlement. Vendor provenance alone does not establish
a downstream grant; this is not a finding that the vendor lacked permission.

The official current [V14 runtime terms](https://visualstudio.microsoft.com/license-terms/vs2026-ga-visualcpp-v14-redist-runtime/)
allow installation/use but prohibit redistribution under those end-user terms.
The linked DOCX was downloaded and its text inspected, without downloading or
running a runtime installer. These permissions must not be confused.

The owner accepted internet during initial setup. The approved direction is:

- Exclude Microsoft runtime DLLs and the VC redistributable EXE from TindaTrack's
  distributed payload. Rebuild the Java/JavaFX image; the old EXE cannot be reused
  unchanged for this design.
- Detect a suitable existing prerequisite on the destination. When absent, obtain
  it directly from Microsoft's official endpoint on that computer, present its
  terms and require the end user's acceptance. Do not mirror it in our installer
  or use GPL text as permission for Microsoft software.
- Verify package signature, version, return/reboot handling and runtime loading
  on clean Windows. Internet is required when obtaining a missing prerequisite;
  offline application use afterward remains the goal. This is not an offline
  installer and the proposed acquisition flow is not yet implemented/tested.
- Obtain separate approval before actually installing prerequisites or changing
  services, protected directories or system permissions. No such change is
  authorized by approval of this document or the application license alone.

This avoids claiming an unverified redistribution entitlement. It does not make
Microsoft's runtime open source, and its source is not part of TindaTrack's GPL
source bundle. Any different runtime version or distribution method needs review.

## Remaining release gates

Application-license adoption is complete, but separate release clearance remains.
MySQL's published MD5 matches and SHA-256 is recorded; its GPG signature has not
yet been verified. Complete corresponding-source archives, notice staging, the
new prerequisite/image build and separately approved Windows installation tests
also remain. No server, database or installer was run during this review.

To repeat the audit without reading private configuration or accessing MySQL:

```powershell
python packaging/mysql/inspect-payloads.py `
  --mysql-zip target/task5-license-review-v1/mysql-8.4.13.1-winx64.zip `
  --javafx-sdk-zip target/task5-license-review-v1/openjfx-21.0.12_windows-x64_bin-sdk.zip `
  --output target/task5-license-review-v1/payload-audit-manual.json
```

Use a new output filename each time; the auditor refuses to overwrite a report
or write outside this project's target folder. It records evidence, not an
automatic legal approval. Source files, schema and business behavior are unchanged.
