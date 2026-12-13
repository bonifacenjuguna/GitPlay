# Commit messages in GitPlay

## Title

`type: what the change does`

- One line, ideally under 72 characters.
- Lowercase after the colon, no full stop at the end.
- Start with a verb: add, fix, refine, remove, improve, update.
- Say what changed, plainly. No slang, jokes or vague words like "stuff" or "changes".
- No scope in brackets.

## Types

| Type | Use for |
|---|---|
| `feat` | A new feature or a visible improvement in behaviour |
| `fix` | A bug or build error |
| `ui` | Looks and layout only |
| `perf` | Speed or smoothness |
| `refactor` | Code cleanup or removal, same behaviour |
| `build` | Gradle, dependencies, hosting and storage setup |
| `test` | Tests |
| `chore` | Repository housekeeping |

A large redesign that also changes behaviour is `feat`.

## Description

Add one for bigger changes; small ones need only the title.

- A blank line after the title.
- Short bullets starting with `- ` and a verb.
- One change per bullet, no full stops.

## Examples

```
fix: update block list model imports
```

```
feat: redesign repository page and remove home phone preview

- Shorten the repository header and remove the duplicate Find button
- Replace the tabs with a pinned pill strip
- Show contributors in one row with a searchable list
```

## When asking an AI assistant

Attach this file, describe the changes (or paste `git diff --staged --stat`), and ask for a title and description that follow it.
