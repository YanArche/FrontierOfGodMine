# Frontier zombie owner skins
Client-only bridge for Frontier's pinned Zombified Player 2.0.1 and NeoForge 21.1.267. The original mod remains unmodified and is downloaded from its original vendor location. Do not deploy the bridge to servers or include the visual test fixture in release packages.

On the configured Frontier server the bridge uses the viewer's existing WoidWatch wardrobe cache. Outside it, the UUID-matched client profile or original renderer retains control. It does not update accounts, permissions, player data, graves, or experience.

Compile src/*.java with javac --release 21 -proc:none using Mixin and NeoForge loader APIs, then package the classes with resources/. The package entry in pack/index.json pins the exact visual-QA JAR.

Visual gate: with the exact upstream and production wardrobe JARs, verified in NeoForge 1.21.1 with the project's wardrobe code fetching an original slim PNG from an isolated mock; a profile-less zombie kept its default skin. The mock is not part of this repository or release. No claim is made of a live two-client run.
