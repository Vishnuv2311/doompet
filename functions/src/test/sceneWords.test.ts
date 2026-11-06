import assert from "node:assert/strict";
import { test } from "node:test";
import { enoughWords } from "../sceneWords";

// The app's SceneWordsTest holds it to these same words
test("too little to draw from", () => {
  for (const words of ["", "   ", "a", "ab", "a b", "aaa", "AAA?", "!!!", "123", "🐱🐱🐱"]) {
    assert.equal(enoughWords(words), false, words);
  }
});

test("enough to draw from", () => {
  for (const words of ["cat", "a car", "my red car, people throw stones at it", "कार", "मेरी बिल्ली", "小猫咪", "кот"]) {
    assert.equal(enoughWords(words), true, words);
  }
});
