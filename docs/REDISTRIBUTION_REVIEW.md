# Day 7 Task 5: redistribution review

Reviewed 2026-11-28 for the existing Task 3 image/Task 4 installer and proposed
local MySQL bundle. **Conditional review; public release is not cleared.**

Update after project-local implementation approval: see the
[compatibility and source obligations](licensing/LICENSE_REVIEW.md),
[review-only proposed LICENSE](licensing/LICENSE.proposed.txt) and
[exact-payload audit](testing/day7-task5-license-evidence.json).
The owner has only VS Code and accepted internet during initial setup. GPLv2-only
has now been adopted for TindaTrack's own source; this does not close binary
redistribution or testing gates. The new
design will exclude Microsoft runtime files from our distribution and acquire a
missing prerequisite directly from Microsoft on the destination. That flow and
the rebuilt image still require implementation/testing; the old EXE remains a preview.

The owner confirmed: open source, with source code supplied. No application
license was previously declared in a root LICENSE file or the Maven POM.
GPLv2-only is proposed for approval; this task does not add or choose that license
on the owner's behalf.

## Components and remaining work

| Component | Evidence and terms reviewed | Required action before release |
| --- | --- | --- |
| TindaTrack 1.0.0 | Existing source/POM has no declared application license. Owner chose open-source distribution. | Approve the exact license, then add its text and appropriate project metadata/notices. Supply complete source and build/setup scripts corresponding to each release, excluding private data. |
| MySQL Community Server 8.4.13.1 x64 ZIP, proposed | Exact official archive inspected in ignored target; published MD5 matches and SHA-256 recorded. Its full LICENSE contains GPLv2 and additional permissions, with an 8.4.13 document heading. No server was executed. | Preserve the full third-party terms and provide required exact source. GPG signature verification and corresponding-source assembly remain pending before executable use/bundling. |
| MySQL Connector/J 9.7.0, already packaged | Cached POM and the actual JAR's root LICENSE identify GPLv2, additional permissions and Universal FOSS Exception 1.0. | Preserve the actual license/additional permissions, copyright and component notices; provide corresponding driver source as required. Use the current exception, not the deprecated MySQL FOSS exception. Confirm the approved application distribution qualifies. |
| Eclipse Temurin/OpenJDK 21.0.10 runtime, already packaged | Local JDK legal files include GPLv2, Classpath exception, assembly exception and component notices. The generated runtime retains JDK module legal directories. | Retain all applicable texts; match corresponding source/build information to the exact shipped vendor binary and comply with its source requirements. Do not assume the exception removes every other obligation. |
| OpenJFX 21.0.12 and Windows natives, already packaged | Matching official SDK inspected: 14 legal files for the four shipped modules; GPLv2/Classpath and graphics notices. All 53 compared native files match the image. Standalone notices remain absent in the current image. | Stage exact notices/exceptions and required corresponding source in a new build. Matching Microsoft DLL provenance is not a downstream redistribution grant. |
| protobuf-java 4.31.1, transitive packaged JAR | Cached parent POM identifies BSD-3-Clause. Upstream v31.1 LICENSE confirms its text. No standalone license/notice was found in the packaged JAR. | Include the required copyright, conditions and disclaimer with the binary distribution. Track the exact version in the component manifest. |
| WiX 3.14.1.8722 build/installer components | Actual portable `LICENSE.TXT` is Microsoft Reciprocal License (MS-RL). Read-only MSI inspection found embedded `WixCA` and `WixUIWixca` binaries, plus UI resources. Tools alone stay under ignored target. | Preserve applicable notices and fulfill source requirements for the embedded covered files. Do not label WiX 3 as EPL or assume no WiX code is distributed because candle/light are build tools. Any new bootstrapper adds another review. |
| JDK jpackage installer helpers | Current MSI Binary table also contains `JpCaDll`. | Include applicable OpenJDK helper notices/source in the installer component inventory; account for generated resources as well as app runtime files. |
| Microsoft VC++/Windows runtime components | MySQL requires a suitable VC++ runtime. Microsoft restricts VC++ redistribution to eligible licensed Visual Studio users under its terms. Existing vendor runtime/native artifacts also contain Microsoft DLLs requiring component-specific review. | Establish the applicable redistribution permission and exact package/DLL terms. VS Code alone does not establish entitlement. Do not bundle a new VC redist EXE or copy system DLLs while rights remain unclear. |
| Maven, Python and local test/build data | Development tools and fixtures are not runtime application payload. | Keep tool caches, test data, private import files, credentials and development paths out of installers/source release archives. Check any future helper that introduces another runtime dependency. |

## Interpretation and boundaries

The proposed GPLv2-only application route fits the owner's stated distribution
intent and Oracle's documented GPL option. This is a proposed implementation
choice, not a claim that every network client must have that license. The current
Connector/J exception permits qualifying FOSS interoperability subject to its
conditions. Separately licensed components keep their own terms. See
[Oracle's distribution policy](https://www.mysql.com/about/legal/licensing/oem/)
and the [Universal FOSS Exception](https://oss.oracle.com/licenses/universal-foss-exception/).

Supplying only TindaTrack's Java source would not finish all source obligations
for the bundled GPL components. Plan to supply complete matching source archives
and necessary build scripts/materials with the release, with component versions,
hashes, upstream provenance and local modifications recorded. Verify the exact
fulfillment method for each license; a generic upstream homepage link is not a
substitute for that check. Preserve installed license texts and third-party notices
in a discoverable licenses directory. No such complete release source/notice
bundle has been assembled by this planning task.

Do not automatically change the application to a proprietary distribution later
while keeping this assessment. Likewise, downloading MySQL separately during setup
does not remove the already packaged Connector/J's license conditions.

## Microsoft runtime gate

The MySQL Windows manual identifies the Visual C++ prerequisite. Microsoft's
redistribution documentation requires appropriate Visual Studio licensing and
terms. The owner confirmed having only VS Code. Entitlement remains unestablished;
the new design therefore excludes Microsoft binaries from our distribution.
The current runtime end-user terms were inspected: installation/use is distinct
from redistribution. A specific prerequisite installer has not been downloaded
or tested. Relevant primary sources:
[MySQL requirements](https://dev.mysql.com/doc/refman/8.4/en/windows-installation.html),
[Microsoft downloads and redistribution conditions](https://learn.microsoft.com/en-us/cpp/windows/latest-supported-vc-redist/),
and [Microsoft redistribution guidance](https://learn.microsoft.com/en-us/cpp/windows/redistributing-visual-cpp-files).

If the binary cannot be bundled under established rights, evaluate a disclosed
vendor-download/end-user installation flow under its applicable terms. It would
require internet at setup time. Do not treat it as a licensing bypass or claim it
is a verified offline solution. No runtime download or system installation is
authorized/performed by this review.

## Exact-payload verification still required

Before accepting a redistribution candidate:

1. Approve the application license and record each binary's exact version,
   source, checksum, signature verification and license evidence.
2. Inspect the complete MySQL ZIP and all selected runtime, native and installer
   components. Resolve conflicting/unclear terms before adding the component.
3. Assemble matching license texts, notices and required corresponding-source
   materials, including OpenJFX/protobuf omissions in the current image and the
   WiX/JDK code embedded in the MSI.
4. Resolve the Microsoft prerequisite and vendor-supplied Microsoft DLL terms.
5. Extend the explicit packaging allowlist to include reviewed legal materials
   and safe schema/setup assets only. Continue rejecting all actual credentials,
   private inventory CSVs, backups, live data files and development caches.
6. Rebuild to a new output directory and audit both payload and installer. Retain
   the old Task 4 output as historical preview evidence; do not overwrite it.

## Additional evidence

- Candidate ZIP/version: [official MySQL 8.4 downloads](https://dev.mysql.com/downloads/mysql/8.4.html).
- Driver/server compatibility: [Connector/J 9.7.0 notes](https://dev.mysql.com/doc/relnotes/connector-j/en/news-9-7-0.html).
- protobuf license text checked: [upstream v31.1 LICENSE](https://raw.githubusercontent.com/protocolbuffers/protobuf/v31.1/LICENSE).
- Local Java evidence: `C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot\legal\java.base\` and the existing image's `runtime\legal\`.
- Local WiX evidence: `target/tools/wix-3.14.1/LICENSE.TXT`; embedded MSI components were inspected without executing the installer.

This is a licensing inventory and action list. It is not a completed exact-payload
clearance, a new license grant, or an integrated MySQL installer.
