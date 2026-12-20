# NexusBank frontend setup

The Angular workspace in `frontend/` contains two applications under `projects/`. Both share one npm lockfile and Angular CLI configuration.

See the [frontend architecture](03-architecture/frontend-architecture.md) for planned libraries, feature structure and client generation. The commands below target the existing applications.

## Run an existing checkout

For the containerized build of both portals, follow the [Docker setup guide](docker-setup.md). Stop the Compose frontend before starting Angular development servers on the same ports.

Use Node.js 24.15.0 or later in the 24.x series and npm 11.16.0. The workspace includes Angular CLI 22.3.1, so you can run the npm scripts without installing the CLI globally.

From the repository root, install dependencies and start the [customer portal](http://localhost:4200).

```powershell
cd frontend
npm ci
npm start -- customer-portal --port 4200
```

In a second terminal at the repository root, start the [employee portal](http://localhost:4201).

```powershell
cd frontend
npm start -- employee-portal --port 4201
```

The explicit ports let both portals run at once. Run builds and tests from `frontend/`, specifying the application name each time.

```powershell
npm run build -- customer-portal
npm run build -- employee-portal
npm test -- customer-portal --watch=false
npm test -- employee-portal --watch=false
```

To reproduce the [Jenkins](jenkins.md) reports locally, run these commands from `frontend/` after installing dependencies with `npm ci`.

```powershell
npm test -- customer-portal --watch=false --coverage --reporters=junit --output-file=coverage/customer-portal/junit.xml
npm test -- employee-portal --watch=false --coverage --reporters=junit --output-file=coverage/employee-portal/junit.xml
```

Each portal has its own folder under `frontend/coverage/`. Open `index.html` for line and branch coverage. Jenkins reads `junit.xml` for individual test results.

## Check portal navigation

Open /home on port 4200 and /dashboard on port 4201. Reload /accounts and /approvals on their respective portals to check deep links. Each portal loads a preview component on demand. Unknown paths return to its landing page. Staff links illustrate possible workspaces until E02 supplies session permissions. They grant no access to banking data.

At 360, 768 and 1280 CSS pixels check for horizontal overflow. Customer links move from the bottom to a sidebar above 48rem. Employee links wrap above the workspace at 42rem and below. Use Tab and Shift+Tab to inspect focus, Enter to follow links and Space to toggle the employee menu. Check the skip link and confirm focus moves into main after navigation.

## Original Angular CLI setup

These commands document how the workspace was created. Skip them for an existing checkout. To recreate it, start in a directory without a `frontend/` folder and make the `ng` command available with `npm install --global @angular/cli@22.3.1`.

```powershell
ng new nexusbank-frontend --directory=frontend --no-create-application --skip-git --package-manager=npm
cd frontend
ng generate application customer-portal --routing --style=scss --standalone --ssr=false
ng generate application employee-portal --routing --style=scss --standalone --ssr=false
```

The first command creates an empty workspace named `nexusbank-frontend` in `frontend/`, selects npm and skips creating a nested Git repository. The next two Angular commands generate standalone applications with routing and SCSS. Both use client-side rendering with server-side rendering disabled.
