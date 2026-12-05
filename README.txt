DONUT PAY FX (Fabric, client-side, for 26.1.2 and 26.3)

Under 10M      nothing
10M to <1B     small popup on the right side
1B to <10B     nuke
10B and up     volcano
Effects are particles and sound on YOUR screen only.

GET THE JAR (free, in a web browser on a computer)
1. Unzip this file.
2. Make a GitHub account and a new repository.
3. "uploading an existing file", then drag in everything INSIDE the payfx folder. Commit.
4. Check that .github/workflows/build.yml is in the repository. Hidden folders are
   sometimes skipped. If it is missing: Add file > Create new file, type the name
   .github/workflows/build.yml and paste in that file's contents.
5. Open the Actions tab > build > Run workflow. Wait for it to finish.
6. Download payfx-26.1.2 (or payfx-26.3) from the bottom of the run page and unzip it.

INSTALL
1. Install Fabric Loader for your Minecraft version (fabricmc.net).
2. Put Fabric API and the payfx jar in your .minecraft/mods folder.

TEST (no money needed)
/payfx test 10m
/payfx test 1b
/payfx test 10b

IF REAL PAYMENTS DO NOTHING
The mod expects the line:  Name paid you $1.5B
If DonutSMP words it differently, copy the exact line and change PAID in
PaymentParser.java.

IF THE BUILD FAILS (red X)
Open the failed step, copy the error lines and send them to Claude.
