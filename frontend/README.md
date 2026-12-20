# Presettle analyst dashboard

Angular app where analysts review the payments Presettle held for review: the queue, each case with the
rules that fired, approve or reject with a note, and the searchable history.

## Development
Start the backend first (see the [main README](../README.md)), with an analyst configured; the `demo`
profile adds `analyst` / `analyst` and synthetic traffic. Then:

```sh
npm ci
npm start      # http://localhost:4200, /api is proxied to http://localhost:8080
npm test       # unit tests (Vitest)
```

In Docker Compose the dashboard runs behind nginx, which forwards `/api` to the backend so the
browser sees a single origin for the session and CSRF cookies.
