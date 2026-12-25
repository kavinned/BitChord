# Apple canvas lookup: zuno parity (Approach A)

Bug: "Welcome To MY World (feat. naevis)" / aespa gets no motion cover. Apple returns
`Welcome To MY World (feat. nævis)`, album `MY WORLD - The 3rd Mini Album - EP`, 206920 ms.
Causes: `æ` not folded (→ `n vis`), exact title/album equality in `matches()`, `matches()` never
run inside Apple's ranked loop (a rejected top hit aborts Apple in `firstHit`), no duration check.

Reference (read-only): zuno `src/datasource/apple/motion.ts`, `motionClient.ts`.
Scope: Android only. No commits.

## Steps (TDD: test → red → code → green)

1. `CanvasArtworkMatchTest` (red first)
   - `nævis` vs `naevis` title matches; `Welcome To MY World` contained in feat title matches.
   - `MY WORLD` vs `MY WORLD - The 3rd Mini Album - EP` album matches (contain).
   - Different title / album / artist still refused; blank-after-normalise (CJK) vs Latin not a free pass.
   - `normalizeForMatch`: æ→ae, œ→oe, ß→ss, ø→o, ł→l, đ→d.
2. `CanvasArtwork.kt`
   - `normalizeForMatch` folds the letters above (after lowercase, before the `[^a-z0-9]` strip).
   - `matches`: title & album use `fuzzy(a,b) = a==b || (both non-blank && (a⊃b || b⊃a))`; album keeps
     `withoutReleaseSuffix()`; artist unchanged (strict).
3. `AppleMusicCanvasTest` (red first)
   - `durationAgrees`: null / ≤0 → true; Δ10_000 ok; Δ10_001 fail.
   - `editionScore`: whole-token across name+album; `remixed`/`editorial` no trigger; wanted-side match +5, else −3.
   - `pickFromHits`: top hit failing `matches()` or `durationAgrees()` falls through to next ranked hit;
     album fetch result failing `matches()` falls through; all fail → null.
4. `AppleMusicCanvas.kt`
   - `search(title, artist, album, durationMs: Long? = null)`.
   - `internal fun durationAgrees(foundMs, wantMs, toleranceMs = 10_000L)`.
   - `internal fun editionScore(...)` replaces substring loop in `score()`; tokens from `normalizeForMatch()`.
   - Ranked loop extracted to `internal fun pickFromHits(ranked, title, artist, album, durationMs, fetchAlbum)`:
     per hit: `CanvasArtwork(name, artist, albumName).matches()` + `durationAgrees` before inline/fetch;
     fetched artwork also `matches()`; rejection → next hit.
   - `get(url, bearer, allowTokenRetry = true)`: 401 → mark rejected, clear cached token, `token()`, retry once.
   - Keep portraitUrl, rendition fallbacks, `searchAlbum`, all-script token scan.
5. `CanvasRepository.kt`
   - `internal fun albumForLookup(album)` drops albums ending ` • M:SS` / ` • MM:SS`.
   - `canvasFor` + `shareClipsFor`: `album = albumForLookup(...)`; Apple gets `song.durationMillis().takeIf { it > 0L }`.
   - Test `albumForLookup` (in `AppleMusicCanvasTest` or repo test).
6. Verify: `.\gradlew.bat :app:testDevDebugUnitTest --tests "com.music.bitchord.data.canvas.*"`.

## Not doing
- Network-level 401 retry test (needs injectable client; `Http.client` is a global).
- Hit-vs-want duration for non-Apple providers.
