---
description: Generate Japanese commit messages based on staged git changes
allowed-tools: Bash(git status:*, git diff:*, git log:*)
---

# Generate Japanese Commit Message

Analyze the current staged git changes and generate appropriate Japanese commit messages.

Steps to follow:
1. Run `git status` to see staged files
2. Run `git diff --cached` to see the actual changes
3. Run `git log --oneline -5` to understand the project's commit message style
4. Based on the changes, generate:
   - A concise Japanese summary line (50 characters or less)
   - A detailed description explaining what was changed and why
   - Follow Japanese commit message conventions

Provide multiple options:
- 簡潔版 (concise version)
- 詳細版 (detailed version with bullet points)
- 機能別版 (feature-focused version)

Focus on:
- What type of change it is (機能追加/バグ修正/改善/設定変更/etc.)
- Which files or components were affected
- The purpose or benefit of the change
- Use appropriate Japanese technical terminology