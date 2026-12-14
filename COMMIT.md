fix: handle offline, expired sessions and failure types clearly

- Add a network monitor that tracks whether the phone is online
- Show an offline bar on the main screens while there is no network
- Reload an offline error screen automatically when the connection returns
- Show different titles for offline, session expired, rate limit and other errors
- Explain on the sign-in screen when GitHub ended the last session
- Add the network state permission to read connectivity
