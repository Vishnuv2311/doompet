#!/bin/zsh
# One Codex image: gen.sh <name> "<what to draw>" [reference images under tools/scenes/brain/...]
# Saves tools/scenes/brain/art/<name>.png. Run from anywhere.
cd ~/Dev/Android/RealityCheck
name=$1; what=$2; shift 2
args=()
for f in "$@"; do args+=(-i "tools/scenes/brain/$f"); done
STYLE="Style: a glossy, realistic 3D render of a human brain, exactly like the attached images: soft pink cortex, wet shiny highlights, thin red veins on the folds, soft studio light from the top left. Plain pure white background, no floor shadow, no border, no text or letters anywhere. Square canvas."
print -r -- "Use your built-in image generation tool (not code, not SVG, not PIL) to make ONE image, then copy the generated PNG to tools/scenes/brain/art/$name.png . $what $STYLE Do nothing else; reply only with the saved path." | codex exec -s workspace-write "${args[@]}" - > "tools/scenes/brain/logs/$name.log" 2>&1
[ -f "tools/scenes/brain/art/$name.png" ] && echo "OK $name" || echo "FAIL $name"
