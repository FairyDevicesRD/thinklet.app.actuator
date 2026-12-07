---
description: Use THINKLET TTS to speak text using actuator-mcp
allowed-tools: mcp__thinklet-actuator-mcp__*
---

# Text-to-Speech Command

Use the THINKLET device's TTS (Text-to-Speech) functionality via the thinklet-actuator-mcp server to speak text aloud.

## Available MCP Tools

The following MCP tool should be available from the thinklet-actuator-mcp server:
- `speak_text`: Convert text to speech and play it on the THINKLET device

## Instructions

1. Check that the `speak_text` MCP tool is available from the actuator-mcp server
2. Extract the text that the user wants to speak (from the message following this command)
3. Call the `speak_text` tool with the text parameter
4. Report the result to the user in Japanese

## Examples

- `/speak こんにちは、世界` - Speak "こんにちは、世界"
- `/speak テストメッセージです` - Speak "テストメッセージです"

## Technical Details

- Uses Android's TextToSpeech with the offline Josee TTS engine (`ai.fd.josee.app.tts`), which must be installed on the THINKLET device
- The tool waits until the speech has finished (up to 45 seconds) before it responds

## Notes

- The actuator-mcp server should be running on the THINKLET device (endpoint: http://<THINKLET device IP>:9000/mcp, or http://localhost:9000/mcp via `adb forward`)
- Japanese and English are supported by Josee TTS; best suited for Japanese text
- Text is limited to 150 characters per call (Josee TTS takes about 0.2 seconds per character); split longer text into several calls
- Concurrent calls are spoken one after another; a call waits at most 10 seconds for the previous speech to finish
- If Josee TTS is not installed, Android falls back to the device's default TTS engine when it supports Japanese (that engine may use the network); otherwise the tool returns an error asking to install Josee TTS
