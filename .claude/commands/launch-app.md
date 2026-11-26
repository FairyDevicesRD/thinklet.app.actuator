---
description: Launch THINKLET apps using actuator-mcp
allowed-tools: mcp__*
---

# App Launch Command

Launch other THINKLET applications using the thinklet-actuator-mcp server.

## Available MCP Tools

The following MCP tool should be available from the thinklet-actuator-mcp server:
- `launch_proximity_checker`: Launch the proximity sensor checker application

## Instructions

1. Check which app launching MCP tools are available from the actuator-mcp server
2. Based on the user's request (following this command), launch the appropriate app:
   - If user wants to launch proximity checker: use `launch_proximity_checker` tool
3. Report the result of the operation to the user in Japanese

## Examples

- `/launch-app proximity` - Launch the proximity sensor checker app
- `/launch-app` - Show available apps that can be launched

## Technical Details

- Uses Android Intent system to launch applications
- Apps must be installed on the THINKLET device
- Currently supported apps:
  - Proximity Checker: Checks proximity sensor functionality

## Notes

- The actuator-mcp server should be running on the THINKLET device (endpoint: http://<THINKLET device IP>:9000/mcp, or http://localhost:9000/mcp via `adb forward`)
- Only the proximity checker (`ai.fd.thinklet.app.proximitychecker`) can be launched; arbitrary apps cannot
- The target application must be installed on the device
- If the app is already running, it may bring it to the foreground
- Additional app launch capabilities can be added to the actuator-mcp server
