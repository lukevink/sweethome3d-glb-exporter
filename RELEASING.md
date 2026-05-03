# Releasing

1. Update `version` in `src/main/resources/ApplicationPlugin.properties`.
2. Run `./build.sh` locally.
3. Commit the source changes and `dist/SweetHome3D-GLB-Exporter.sh3p`.
4. Create and push a matching version tag:

```sh
git tag v0.1.0
git push origin main --tags
```

Pushing a `v*` tag creates a GitHub Release and attaches `dist/SweetHome3D-GLB-Exporter.sh3p`.
