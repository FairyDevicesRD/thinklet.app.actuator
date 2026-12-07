---
description: Launch THINKLET apps using actuator-mcp
allowed-tools: mcp__thinklet-actuator-mcp__*
---

# App Launch Command

Launch other THINKLET applications using the thinklet-actuator-mcp server.

## Available MCP Tools

The following MCP tool should be available from the thinklet-actuator-mcp server:
- `launch_app`: Launch an allowed application. The `app` parameter (string, required) is one of the names configured in `launchApps` of `actuator_config.json` (default: `proximity-checker` only)

## Instructions

1. Check the `launch_app` tool from the actuator-mcp server. The allowed names are listed in the `app` parameter's `enum` and in the tool description
2. Based on the user's request (following this command), call `launch_app` with the matching `app` name
   - If user wants to launch the proximity checker: `app` = `proximity-checker`
3. Report the result of the operation to the user in Japanese. Note that "起動を要求しました" means the request was accepted, not that the screen is confirmed to be shown

## Examples

- `/launch-app proximity-checker` - Launch the proximity sensor checker app
- `/launch-app` - Show the apps that can be launched (the `enum` of `launch_app`)

## Technical Details

- Uses Android Intent system to launch applications
- Apps must be installed on the THINKLET device
- Only apps listed in `launchApps` can be launched; arbitrary packages cannot
- See README "起動できるアプリの設定" for the config format

## Notes

- The actuator-mcp server should be running on the THINKLET device (endpoint: http://<THINKLET device IP>:9000/mcp, or http://localhost:9000/mcp via `adb forward`)
- Changing `launchApps` requires restarting the app and reconnecting the MCP client
- If the app is already running, it may bring it to the foreground
