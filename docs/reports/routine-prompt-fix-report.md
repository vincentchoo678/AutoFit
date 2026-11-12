# Routine generation INVALID_RESPONSE: fix report

## Symptom
Generating a routine (NEW, General fitness, 3 days, Home) failed with "The AI's answer couldn't be read".

## Diagnosis (emulator-5554, debug build, `adb install -r`, logcat tag `ClaudeAiClient`)
Added DEBUG-only logging (`BuildConfig.DEBUG`) in `ClaudeAiClient`: HTTP status, stop_reason, content block types,
usage, API error type/message on non-2xx, first 500 chars of the text block. It never logs the key, headers or request body.

Before the fix:
```
DEBUG http=200 stop_reason=max_tokens blocks=[thinking] usage={"input_tokens":7528,...,"output_tokens":4096,
"output_tokens_details":{"thinking_tokens":4096}...} text[0..500]=null
```
**Real cause:** the model spent all 4096 `max_tokens` on a hidden thinking block, so no text/JSON was produced
(`stop_reason=max_tokens`), which the client correctly maps to INVALID_RESPONSE.

**The suspected cause was NOT the cause.** The request was HTTP 200, so the `anthropic-version: 2023-06-01` header and
`output_config.format` were accepted; schema was not rejected; no refusal. The version header was therefore left
unchanged (the swap call is untouched, existing swap tests unchanged).

## Fix (`ClaudeAiClient.kt`, routine call only)
- Send `"thinking": {"type": "disabled"}` with the routine request (schema-constrained output needs no hidden reasoning).
- Routine `max_tokens` raised 4096 to 8192 (`MAX_TOKENS_ROUTINE`) so a full routine JSON has headroom.
- Swap request is unchanged (4096, no thinking field). Model strings untouched. No parsing leniency added.

After the fix (same flow on the emulator):
```
DEBUG http=200 stop_reason=end_turn blocks=[text] usage={...,"output_tokens":1491,"output_tokens_details":{"thinking_tokens":0}...}
text[0..500]={"routineName":"3-Day Full Body (Home Dumbbells)","days":[...
```
The app then showed the "Make 3-Day Full Body (Home Dumbbell) your active routine?" prompt (Keep current / Make active).
Note: logcat shows two successful calls (second with a slightly different routine, input tokens 7528 to 7805). I did not
investigate why; it looks like the existing local-validation repair retry, but that is unverified.

## Tests (added to `ClaudeAiClientTest`, none removed or weakened)
- `routineRequest_disablesThinking_andAllowsRoomForTheJson`
- `swapRequest_isUnchanged_noThinkingField_and4096Tokens` (also asserts version header still `2023-06-01`)
- `thinkingOnlyReply_cutOffByMaxTokens_isInvalidResponse`

## Results
- `.\gradlew.bat assembleDebug`: BUILD SUCCESSFUL
- `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL, 1029 tests, 0 failures, 0 skipped
- Not committed.

## Follow-up for you
The DEBUG logging is guarded by `BuildConfig.DEBUG`, but it goes through the existing `log` lambda (`Log.w`); keep or remove as you prefer.
