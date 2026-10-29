#!/bin/sh
# Contact sheet of a scene's images on a checker background
id=$1; d=out/$id
{ echo '<body style="margin:0;display:flex;flex-wrap:wrap;gap:6px;padding:6px;background:#888;font:12px sans-serif">'
  for f in $d/*.png; do echo "<figure style=\"margin:0;background:repeating-conic-gradient(#ccc 0 25%,#fff 0 50%) 0 0/20px 20px\"><img src=\"$(basename $f)\" width=220 height=220><figcaption style=\"background:#fff\">$(basename $f .png)</figcaption></figure>"; done
  echo '</body>'; } > $d/sheet.html
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --hide-scrollbars --window-size=940,520 --screenshot="$PWD/$d-sheet.png" "file://$PWD/$d/sheet.html" 2>/dev/null
