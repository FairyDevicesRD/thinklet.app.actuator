---
description: Control THINKLET device volume using actuator-mcp
allowed-tools: mcp__*
---

# Volume Control Command

Control the volume of the THINKLET device using the thinklet-actuator-mcp server.

## Available MCP Tools

The following MCP tools should be available from the thinklet-actuator-mcp server:
- `volume_up`: Increase volume by one step
- `volume_down`: Decrease volume by one step
- `set_volume`: Set volume to a specific level

## Instructions

1. Check which volume-related MCP tools are available from the actuator-mcp server
2. Based on the user's request (following this command), perform the appropriate action:
   - If user wants to increase volume: use `volume_up` tool
   - If user wants to decrease volume: use `volume_down` tool
   - If user specifies a volume level: use `set_volume` tool with the specified level
3. Report the result of the operation to the user in Japanese

## Examples

- `/volume up` - Increase volume by one step
- `/volume down` - Decrease volume by one step
- `/volume 5` - Set volume to level 5

## Notes

- The actuator-mcp server should be running on the THINKLET device (default: http://localhost:9000)
- Volume levels typically range from 0 (mute) to a maximum level (device-dependent)
- Operations use the THINKLET SDK's audio control functionality
