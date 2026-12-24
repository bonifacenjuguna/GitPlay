# GitPlay roadmap

## Multi-Provider Account Support

Expand GitPlay to support four Git platforms:

1. GitHub (existing)
2. GitLab
3. Bitbucket
4. Azure DevOps

### Requirements

- Add sign-in and account connection options for all four providers.
- Support multiple accounts, including multiple accounts from the same provider.
- Treat each connected account as another account in GitPlay, regardless of its provider.
- Allow users to switch between connected accounts.
- Maintain one consistent UI/UX across all providers.
- Keep the same navigation, design language and interaction patterns.
- Provide provider-specific features and capabilities where available.
- Preserve the existing GitHub functionality.

**Goal:** One GitPlay application supporting four Git platforms, multiple accounts and a consistent user experience, with features adapting to the selected provider.

## Provider roadmaps

Each provider has its own roadmap file. This file stays the overview for the multi-provider work.

| Provider | Roadmap | Status |
| --- | --- | --- |
| GitHub | [GITHUB_ROADMAP.md](GITHUB_ROADMAP.md) | Existing, feature work continues there |
| GitLab | [GITLAB_ROADMAP.md](GITLAB_ROADMAP.md) | Roadmap to be added |
| Bitbucket | [BITBUCKET_ROADMAP.md](BITBUCKET_ROADMAP.md) | Roadmap to be added |
| Azure DevOps | [AZURE_DEVOPS_ROADMAP.md](AZURE_DEVOPS_ROADMAP.md) | Roadmap to be added |
