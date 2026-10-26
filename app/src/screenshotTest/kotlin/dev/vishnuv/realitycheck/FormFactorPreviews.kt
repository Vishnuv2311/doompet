package dev.vishnuv.realitycheck

import androidx.compose.ui.tooling.preview.Preview

// One reference image per major form factor, so layout changes show up on every window size.
// Same sizes as Devices.PHONE/FOLDABLE/TABLET/DESKTOP, written out because the screenshot
// renderer ignores the "spec:id=reference_…" form those constants use and renders a phone.
@Preview(name = "Phone", device = "spec:width=411dp,height=891dp,dpi=420", showBackground = true)
@Preview(name = "Foldable", device = "spec:width=673dp,height=841dp,dpi=420", showBackground = true)
@Preview(name = "Tablet", device = "spec:width=1280dp,height=800dp,dpi=240", showBackground = true)
@Preview(name = "Desktop", device = "spec:width=1920dp,height=1080dp,dpi=160", showBackground = true)
annotation class FormFactorPreviews
