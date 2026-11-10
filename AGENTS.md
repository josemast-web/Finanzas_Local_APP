# Agent instructions (pointer)
This file exists so coding tools that look for AGENTS.md (for example Codex, Cursor,
or Gemini CLI configured with contextFileName) find the project rules.

The single source of truth is `CLAUDE.md`. Despite its name it is tool-independent.
Read it in full before any change, then the documents it lists under
"Architecture and authoritative documents". Do not copy rules into this file;
update `CLAUDE.md` instead so the two never drift.
