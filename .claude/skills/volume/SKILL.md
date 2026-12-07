---
description: Control THINKLET device volume using actuator-mcp
allowed-tools: mcp__thinklet-actuator-mcp__*
---

# Volume Control Command

Control the volume of the THINKLET device using the thinklet-actuator-mcp server.

## Available MCP Tools

The following MCP tools should be available from the thinklet-actuator-mcp server:
- `volume_up`: Increase volume by one step
- `volume_down`: Decrease volume by one step

## Instructions

1. Check which volume-related MCP tools are available from the actuator-mcp server
2. Based on the user's request (following this command), perform the appropriate action:
   - If user wants to increase volume: use `volume_up` tool
   - If user wants to decrease volume: use `volume_down` tool
   - Setting a specific volume level is not supported; repeat `volume_up` / `volume_down` instead
3. Report the result of the operation to the user in Japanese

## Examples

- `/volume up` - Increase volume by one step
- `/volume down` - Decrease volume by one step

## Notes

- The actuator-mcp server should be running on the THINKLET device (endpoint: http://<THINKLET device IP>:9000/mcp, or http://localhost:9000/mcp via `adb forward`)
- The tool reports that the operation was sent; the THINKLET SDK does not report whether the volume actually changed
- Operations use the THINKLET SDK's audio control functionality
