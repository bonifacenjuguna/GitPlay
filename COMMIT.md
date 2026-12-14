fix: detect missing OAuth scopes and approve them without revoking

- Read granted OAuth scopes from every GitHub response
- Compare granted scopes with the scopes GitPlay asks for
- Show an Approve banner when a scope is missing
- Open GitHub with only the missing permissions instead of revoking the app
- Name the missing permission when GitHub refuses a request for it
- Ask for write:org instead of read:org so organizations are read and write
- Always request project and write:org even when the scope list is shorter
- Show Approve or Grant organization access on an empty Organizations screen
- Link to the GitPlay authorization page to grant an organization
- Add 21 more unused permissions to the roadmap
- Document the scope checks
