# AFRINA 3D Avatar Asset Requirements (`.glb` Production Pipeline)

The current repository includes:
- A real-time OpenGL ES 2.0 3D renderer (`Avatar3DGLRenderer`)
- A binary glTF 2.0 `.glb` parser (`GlbModelLoader`)
- A valid reference asset (`app/src/main/assets/avatars/test_reference_avatar.glb`) for pipeline verification
- Parametric articulated 3D humanoid rigs (`Procedural3DAvatarRigBuilder`) for immediate live rendering

To upgrade from the parametric reference meshes to artist-authored photorealistic / stylized character models for **NAFAS**, **AVA**, and **RADIN**, supply binary `.glb` files matching the specifications below.

---

## 1. Expected Asset Paths
- `app/src/main/assets/avatars/nafas_base.glb` — Lead AI Engineer (Female, ~172 cm, poised executive build)
- `app/src/main/assets/avatars/ava_base.glb` — Fashion & Education Specialist (Female, ~177 cm, tall hourglass build)
- `app/src/main/assets/avatars/radin_base.glb` — Fitness & Grooming Specialist (Male, ~187 cm, broad-shouldered athletic muscular build)
- Modular wardrobe & accessory `.glb` overlays under `app/src/main/assets/avatars/wardrobe/`

## 2. File Format & Geometry Budget
- **Format:** Binary glTF 2.0 (`.glb`, magic `0x46546C67`, version `2`, single embedded BIN chunk or KTX2/PNG PBR textures).
- **Scale & Orientation:** Meters (`1 unit = 1m`), `Y-up`, avatar facing `+Z`, feet resting cleanly at `Y = 0.0`.
- **Vertex Budget (Mobile 60 FPS):**
  - Head + Face: `6,000 – 12,000` triangles
  - Body + Wardrobe: `12,000 – 22,000` triangles
  - Hair / Beard: `3,000 – 6,000` triangles (alpha-cutout or stylized cards)
  - Total per character: **≤ 40,000 triangles**

## 3. Skeleton & Rigging Hierarchy
Standard humanoid bone naming (Mixamo / glTF Humanoid compatible):
- `Hips` -> `Spine` -> `Spine1` -> `Spine2` -> `Neck` -> `Head`
- `LeftShoulder` -> `LeftArm` -> `LeftForeArm` -> `LeftHand`
- `RightShoulder` -> `RightArm` -> `RightForeArm` -> `RightHand`
- `LeftUpLeg` -> `LeftLeg` -> `LeftFoot` -> `LeftToeBase`
- `RightUpLeg` -> `RightLeg` -> `RightFoot` -> `RightToeBase`

## 4. Facial Blendshapes (Morph Targets for TTS Lip-Sync & Emotion)
- Visemes: `viseme_sil`, `viseme_aa`, `viseme_E`, `viseme_I`, `viseme_O`, `viseme_U`, `viseme_PP`, `viseme_FF`, `viseme_TH`
- Expressions: `eyeBlinkLeft`, `eyeBlinkRight`, `jawOpen`, `mouthSmileLeft`, `mouthSmileRight`, `browInnerUp`
- Face mesh primitive must remain tagged (`HeadMesh` / `FaceMesh`) so the GLSL privacy shader (`uPrivacyMode` blur & pixelation) isolates only the face region.

## 5. PBR Materials
- `pbrMetallicRoughness` with `baseColorFactor` (already parsed by `GlbModelLoader`), `baseColorTexture`, `normalTexture`, and `roughnessFactor`.
- Separate material slots for `Skin`, `OutfitPrimary`, `OutfitAccent`, `Hair`, and `EyeCornea` to allow runtime color & shader swapping (`HUMAN_PHOTOREALISTIC` vs `CARTOON_STYLIZED`).
