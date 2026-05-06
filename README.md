# Sweet Home 3D GLB Exporter

A Sweet Home 3D plugin that exports a project as glTF 2.0, either as a single `.glb` file or as split `.gltf` + `.bin` + texture files.

The exporter is built for downstream automation and visualization workflows. It keeps the Sweet Home 3D structure as much as possible, names important objects predictably, and preserves separate groups for rooms, floors, ceilings, walls, furniture, doors, windows, and lights.

## Download

The packaged plugin is committed in this repository:

`dist/SweetHome3D-GLB-Exporter.sh3p`

## Install

1. Download `SweetHome3D-GLB-Exporter.sh3p`.
2. Double-click the `.sh3p` file, or copy it into your Sweet Home 3D plugins folder.
3. Restart Sweet Home 3D.
4. Open a project and choose `3D view` -> `Export to GLB / glTF...`.

## Export Options

- `GLB, everything contained`: creates one `.glb` file with embedded geometry and textures.
- `glTF, split into .gltf, .bin, and textures`: creates a `.gltf` file plus external binary and PNG texture files. This can be easier to inspect and currently works better in some importers.
- `Optimize size and performance`: resizes textures to a maximum of 512 x 512 pixels. This is enabled by default.

## Exported Structure

The root node is named after the Sweet Home 3D project file, not the full file path. For example:

`Pjjnboomstraat101-HA-Onefloor.sh3d` -> `Pjjnboomstraat101-HA-Onefloor`

Top-level groups:

- `rooms`
- `floors`
- `ceilings`
- `walls`
- `doors`
- `windows`
- `lights`
- `furniture`

Exported item names are prefixed by type and spaces are converted to underscores:

- `light_Mini_spot.013`
- `door_Front_door`
- `window_Kitchen_window`
- `room_R01_Living_room`
- `floor_R01_Living_room`
- `wall_<sweet_home_3d_wall_id>`
- `furniture_Table`

Room nodes include extras for:

- `type`
- `roomName`
- `roomIdText`
- `sweetHome3dId`

The exporter checks room properties named `presetId` and `idText` before falling back to the Sweet Home 3D object id.

## Ceiling Light Tagging

Lights can be tagged as ceiling lights for downstream cards or viewers.

Two supported ways:

- Set a Sweet Home 3D light custom property `glbLightType=ceilinglight`
- Start the light name with one of:
  `ceilinglight_`
  `ceilinglight.`
  `ceiling_light_`
  `ceiling_light.`

When a light is tagged this way:

- The exporter stores `lightCategory=ceilinglight` and `ceilingLight=true` in the glTF node extras.
- If the marker came from the light name, the marker is stripped from the exported light name.

Example:

`ceilinglight_kitchen_spot_01` in Sweet Home 3D exports as `light_kitchen_spot_01` with ceiling-light metadata.

## Home Assistant Hints

To reduce manual setup in the `3DHome` card, you can store Home Assistant hints directly in Sweet Home 3D custom properties.

Supported light property:

- `haEntity`

Example:

- Light name: `kitchen_table`
- Custom property: `haEntity=light.kitchen_table`

Supported room properties:

- `haEntity`
- `haTapAction`
- `haService`
- `haTargetEntity`

Recommended room patterns:

- Toggle one entity on room tap:
  `haEntity=light.living_room`
- Trigger a scene or script:
  `haService=scene.turn_on`
  `haTargetEntity=scene.living_room_evening`

These values are exported into glTF extras so the `3DHome` card can auto-bind them.

## Geometry Notes

- Walls use Sweet Home 3D's native wall geometry so door and window cutouts are preserved.
- Furniture groups are exported as groups where possible, so child furniture stays under the group node.
- Doors, windows, and lights are exported into their own top-level groups instead of being mixed into generic furniture.
- The exported scene is scaled from Sweet Home 3D centimeters to glTF meters.
- Texture samplers use repeat wrapping so wall, floor, and ceiling textures can tile instead of stretching from one edge.

## Build

Requirements:

- macOS with Sweet Home 3D installed in `/Applications/Sweet Home 3D.app`
- JDK 8 or newer

Build:

```sh
./build.sh
```

If Sweet Home 3D is installed somewhere else, point the build at the folder containing `SweetHome3D.jar`:

```sh
SH3D_APP_LIB="/path/to/Sweet Home 3D.app/Contents/app" ./build.sh
```

The build writes:

`dist/SweetHome3D-GLB-Exporter.sh3p`

## Release

The `dist/SweetHome3D-GLB-Exporter.sh3p` artifact is intentionally tracked so people can download the plugin directly from GitHub.

To release a new version:

1. Update `version` in `src/main/resources/ApplicationPlugin.properties`.
2. Run `./build.sh`.
3. Commit the source changes and updated `.sh3p`.
4. Tag and push:

```sh
git tag v0.1.0
git push origin main --tags
```

Pushing a `v*` tag creates a GitHub Release and attaches the `.sh3p` artifact.

## Validation Helpers

This repository includes small Node.js scripts for checking or transforming exported glTF files:

- `scripts/validate-glb.js`
- `scripts/glb-to-separate-gltf.js`
- `scripts/repair-glb-for-c4d.js`
- `scripts/scale-glb-positions.js`

Install the validation dependency with:

```sh
npm install
```
