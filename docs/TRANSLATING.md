# Translating DYNASTY

DYNASTY speaks English. Everything it says can be translated with one language file, and nothing in the code has to change.

## Where the words are

| What | Where the English stands |
|---|---|
| Menus, books, news, items, tips, the guide | `dynasty-mod/src/main/resources/assets/dynasty/lang/en_us.json` |
| Stories, conversations, notices, spells, perks, enchantments | The files in `dynasty-rpg/src/main/resources/data/dynasty/rpg/`, so that whoever writes them can read them in order |
| The chronicle | `dynasty-content/src/main/resources/data/dynasty/lang/chronicle.en_us.json` |

A translation does not have to look for them. This collects all of it, about 6,000 texts, in one file:

```bash
./gradlew :dynasty-mod:test --tests '*LanguageTest'
# writes dynasty-mod/build/words/en_us.json
```

## Making a translation

1. Copy that file to `dynasty-mod/src/main/resources/assets/dynasty/lang/<language>.json`, such as `de_de.json`, and translate the right-hand side. A resource pack with the same path works too.
2. Keep the gaps. `%1$s` is the first thing that is filled in, `%2$s` the second; they may stand in another order. `%%` is a percent sign.
3. What is left out stays English, so a translation can grow bit by bit.
4. Run the command above again. It fails if a key does not exist or a gap went missing.

Names of people, places and houses are made up when a world begins and stay as they are.

## Seeing what was forgotten

`tools/lang/pseudo.py` turns every text into marked letters and makes it a third longer. What still reads as plain English in the game is not translated anywhere, and what runs out of its frame has too little room for other languages.

```bash
python3 tools/lang/pseudo.py dynasty-mod/build/run/clientGameTest
./gradlew :dynasty-mod:runClientGameTest -x :dynasty-mod:deleteGameTestRunDir     # with JAVA_TOOL_OPTIONS=-Ddynasty.tour=screens
```

## Letters

Running text uses Minecraft's own letters, which cover nearly every script. Headings have letters of their own (`tools/art/letters.py`) for the Latin alphabets of Europe with all their marks; any other script falls back to Minecraft's.
