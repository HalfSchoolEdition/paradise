# Digital grass animation port

The 1.2 animation has been split into a transparent overlay atlas and a base texture.
The atlas is `common/src/main/resources/assets/paradise/textures/block/digital_grass_overlay.png`.
It contains the original grey-line pixels extracted from the old animation frames; all
pixels outside the line are fully transparent.

The `:common:generateDigitalGrassOffsets` Gradle task creates the eight phase-shifted
animated overlay textures, their `.mcmeta` files, eight model variants, and the blockstate
variants for both the normal digital grass block and its barrier. The generated files live
under `common/build/generated/resources/digitalGrass` and are not intended to be committed.
The `processResources` task depends on the generator automatically.

Run a normal build, or run the generator directly with:

```bash
./gradlew :common:generateDigitalGrassOffsets
```

The block's `offset` property uses the same deterministic Perlin-based position function
as the 1.2 implementation. The chunk generator assigns the property directly because
chunk population does not reliably invoke normal block placement callbacks.
