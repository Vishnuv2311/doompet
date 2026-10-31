package dev.vishnuv.realitycheck.scene.frames

// 12 frames: idle0 0,1; hit0 2,3; idle1 4; hit1 5; death 6,7; dead 8; hand 9; stone 10,11
fun testScene(toss: Throw? = testThrow()) = SceneFile(
    format = 1, name = "Test", frames = (0 until 12).map { "f%03d.webp".format(it) },
    clips = mapOf(
        "idle0" to Clip(listOf(0, 1), 2f), "hit0" to Clip(listOf(2, 2, 3), 10f),
        "idle1" to Clip(listOf(4), 1f), "hit1" to Clip(listOf(5), 10f),
        "death" to Clip(listOf(6, 7), 5f), "dead" to Clip(listOf(8), 1f),
        "hand" to Clip(listOf(9, 9, 9, 9), 10f), "stone" to Clip(listOf(10, 11), 12f),
    ),
    stages = listOf(Stage(0f, "idle0", "hit0"), Stage(0.5f, "idle1", "hit1"), Stage(1f, "dead", enter = "death")),
    toss = toss,
)

fun testThrow(edges: List<Side> = listOf(Side.LEFT, Side.RIGHT), faces: Faces = Faces.RIGHT, thrower: Boolean = true) = Throw(
    edges = edges,
    thrower = if (thrower) Thrower("hand", 0.4f, faces, release = 2) else null,
    thrown = Thrown("stone", 0.2f, Point(0.5f, 0.5f), lift = 0.3f, ms = 600),
)

// The test scene with weights: at the fewest frames idle0 is [0, 0], hit0 [2, 2, 2] and stone [10, 10]
fun weightedScene() = testScene().copy(weights = listOf(100, 10, 100, 40, 100, 100, 100, 30, 100, 100, 100, 20))
