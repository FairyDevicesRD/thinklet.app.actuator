---
description: Use THINKLET TTS to speak text using actuator-mcp
allowed-tools: mcp__*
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

- Uses Mimi NICT TTS service for Japanese text-to-speech
- Audio playback: 16kHz, 16-bit, Mono PCM
- Requires valid Mimi API credentials configured in the actuator app

## Notes

- The actuator-mcp server should be running on the THINKLET device (default: http://localhost:9000)
- Best suited for Japanese text, as it uses NICT TTS
- Text length may be limited by the TTS service
