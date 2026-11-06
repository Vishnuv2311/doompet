package dev.vishnuv.realitycheck.ui.builder

import androidx.annotation.DrawableRes
import dev.vishnuv.realitycheck.R

// The art styles Our AI, Your AI and the market know: one list, so the tabs can't drift apart. The server checks these
// by name and has its own words for each (functions/src/prompts.ts), so a new one needs a server deploy, and older
// builds drop a listing with a style they don't know. The first four names are the original ones; PHOTO keeps its
// name for old jobs and listings. Names are plain words, never other companies' names. words: what Your AI's message
// tells the user's AI, in English (it is read by an AI). sample: a cat drawn in that style (tools:
// .agent/your-ai-flow/gen), or a frame of a sample scene for the first four.
enum class KitStyle(val label: String, val words: String, val group: LookGroup, @DrawableRes val sample: Int) {
    CARTOON("Cartoon", "Bold flat cartoon sticker", LookGroup.MOST, R.drawable.style_cartoon),
    CLAY("3D clay", "Cute 3D clay figure", LookGroup.MOST, R.drawable.style_clay),
    PIXEL("Pixel art", "Chunky pixel art", LookGroup.MOST, R.drawable.style_pixel),
    ANIME("Anime", "Anime TV show", LookGroup.MOST, R.drawable.look_anime),
    SOFT_ANIME("Soft anime film", "Soft hand-painted anime film with gentle colours", LookGroup.MOST, R.drawable.look_soft_anime),
    FILM_3D("3D film", "Glossy 3D animated family film", LookGroup.MOST, R.drawable.look_film_3d),
    COMIC("Comic book", "American comic book with halftone dots", LookGroup.MOST, R.drawable.look_comic),
    CHIBI("Chibi", "Chibi with a huge head", LookGroup.DRAWN, R.drawable.look_chibi),
    MANGA("Manga ink", "Black and white manga ink", LookGroup.DRAWN, R.drawable.look_manga),
    POP_ART("Pop art", "Pop art with bold flat colours", LookGroup.DRAWN, R.drawable.look_pop_art),
    KAWAII("Kawaii sticker", "Kawaii sticker with a thick white outline", LookGroup.DRAWN, R.drawable.look_kawaii),
    SKETCH("Pencil sketch", "Pencil sketch", LookGroup.DRAWN, R.drawable.look_sketch),
    CRAYON("Crayon", "Wax crayon child's drawing", LookGroup.DRAWN, R.drawable.look_crayon),
    WATERCOLOUR("Watercolour", "Loose watercolour", LookGroup.PAINTED, R.drawable.look_watercolour),
    OIL("Oil painting", "Thick oil painting", LookGroup.PAINTED, R.drawable.look_oil),
    WOODBLOCK("Woodblock", "Japanese woodblock print", LookGroup.PAINTED, R.drawable.look_woodblock),
    MADHUBANI("Madhubani", "Indian Madhubani folk art", LookGroup.PAINTED, R.drawable.look_madhubani),
    STAINED_GLASS("Stained glass", "Stained glass", LookGroup.PAINTED, R.drawable.look_stained_glass),
    GRAFFITI("Graffiti", "Spray paint graffiti", LookGroup.PAINTED, R.drawable.look_graffiti),
    PLUSH("Plush toy", "Soft plush toy", LookGroup.CRAFT, R.drawable.look_plush),
    BRICKS("Toy bricks", "Built from plastic toy bricks", LookGroup.CRAFT, R.drawable.look_bricks),
    BLOCKS("Block world", "Blocky voxel game cubes", LookGroup.CRAFT, R.drawable.look_blocks),
    LOW_POLY("Low poly", "Low poly 3D", LookGroup.CRAFT, R.drawable.look_low_poly),
    PAPER("Paper cutout", "Layered paper cutout", LookGroup.CRAFT, R.drawable.look_paper),
    ORIGAMI("Origami", "Folded origami paper", LookGroup.CRAFT, R.drawable.look_origami),
    NEON("Neon", "Glowing neon lines", LookGroup.MOOD, R.drawable.look_neon),
    VAPORWAVE("Vaporwave", "Vaporwave pastel 80s", LookGroup.MOOD, R.drawable.look_vaporwave),
    PHOTO("Realistic", "Realistic", LookGroup.MOOD, R.drawable.style_photo),
}

enum class LookGroup { MOST, DRAWN, PAINTED, CRAFT, MOOD }
