// Writes Cat's stage pictures for the iPhone app into ios/Shared/Cat.xcassets.
// Each is a 512 px square with the paws on the line at (256, 470), placed exactly as generate_lottie.py places the
// poses in the Android Lottie, so both phones show the same Cat. Run from the repository root:
//   swift tools/animals/export_ios.swift
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
let art = root.appending(path: "tools/animals/art")
let catalog = root.appending(path: "ios/Shared/Cat.xcassets")
let noteArt = root.appending(path: "ios/Monitor/NoteArt")
let size = 512
let feet = CGPoint(x: 256, y: 470)

struct Pose {
    let name: String
    let source: String
    let cell: CGRect  // the part of the source this pose may draw from
    let bounds: [CGFloat]  // visible left, top, right, bottom
    let zoom: CGFloat
}

// generate_lottie.py's ANIMALS['cat']: 3 cells across, rows divided at y=568, every living pose drawn at the
// healthy pose's scale (392 px tall)
let livingZoom: CGFloat = 392 / (520 - 81)
func cell(_ column: Int, _ row: Int) -> CGRect {
    CGRect(x: column * 512, y: row == 0 ? 0 : 568, width: 512, height: row == 0 ? 568 : 456)
}
// death-bounds.json's cat, at the cutout's full size; the Lottie halves both, which gives the same placement
let dead: [CGFloat] = [35, 461, 1219, 849]
let poses = [
    Pose(name: "cat_healthy", source: "cat.png", cell: cell(0, 0), bounds: [78, 81, 438, 520], zoom: livingZoom),
    Pose(name: "cat_worried", source: "cat.png", cell: cell(2, 0), bounds: [1068, 107, 1425, 521], zoom: livingZoom),
    Pose(name: "cat_hurt", source: "cat.png", cell: cell(0, 1), bounds: [61, 631, 473, 929], zoom: livingZoom),
    Pose(name: "cat_flinch", source: "cat.png", cell: cell(1, 1), bounds: [571, 627, 988, 929], zoom: livingZoom),
    Pose(name: "cat_dead", source: "cat_dead.png", cell: CGRect(x: 0, y: 0, width: 1254, height: 1254), bounds: dead,
         zoom: 440 / (dead[2] - dead[0])),
]

func load(_ url: URL) -> CGImage {
    guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
          let image = CGImageSourceCreateImageAtIndex(source, 0, nil) else { fatalError("Can't read \(url.path)") }
    return image
}

// Top-left coordinates throughout, as in the Lottie: the bottom middle of the pose's bounds lands on the paw line
func render(_ pose: Pose, from image: CGImage) -> CGImage {
    let context = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0,
                            space: CGColorSpace(name: CGColorSpace.sRGB)!,
                            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    context.interpolationQuality = .high
    context.translateBy(x: 0, y: CGFloat(size))
    context.scaleBy(x: 1, y: -1)
    context.translateBy(x: feet.x, y: feet.y)
    context.scaleBy(x: pose.zoom, y: pose.zoom)
    context.translateBy(x: -(pose.bounds[0] + pose.bounds[2]) / 2, y: -pose.bounds[3])
    context.clip(to: pose.cell)
    // CoreGraphics draws images bottom-up; flip once more so the source's top row stays on top
    context.translateBy(x: 0, y: CGFloat(image.height))
    context.scaleBy(x: 1, y: -1)
    context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
    return context.makeImage()!
}

func write(_ json: String, to url: URL) throws {
    try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    try (json + "\n").write(to: url, atomically: true, encoding: .utf8)
}

try write(#"{ "info" : { "author" : "xcode", "version" : 1 } }"#, to: catalog.appending(path: "Contents.json"))
for pose in poses {
    let folder = catalog.appending(path: "\(pose.name).imageset")
    try write(#"{ "images" : [ { "filename" : "\#(pose.name).png", "idiom" : "universal" } ], "info" : { "author" : "xcode", "version" : 1 } }"#,
              to: folder.appending(path: "Contents.json"))
    let image = render(pose, from: load(art.appending(path: pose.source)))
    // The same picture as a plain file for the Monitor's hit notes: an attachment needs a file, and the Monitor's
    // 6 MB can't spare decoding one from the catalog
    try FileManager.default.createDirectory(at: noteArt, withIntermediateDirectories: true)
    for url in [folder.appending(path: "\(pose.name).png"), noteArt.appending(path: "\(pose.name).png")] {
        let destination = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil)!
        CGImageDestinationAddImage(destination, image, nil)
        guard CGImageDestinationFinalize(destination) else { fatalError("Can't write \(url.path)") }
        print("wrote \(url.path)")
    }
}
