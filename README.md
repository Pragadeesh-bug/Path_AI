# Path Accessibility AI (Java 21 + Spring Boot + MySQL)

An AI-powered assistive pedestrian route detection and recommendation system built in **Java 21**, **Spring Boot 4.2.0**, **MySQL**, **ONNX Runtime**, and **Leaflet.js**.

## Key Implemented Modules

1. **Pedestrian Campus Graph & Database (MySQL + Spring Data JPA)**
   - `CampusNode` & `PathSegment` store buildings, junctions, stairs, ramps, crossings, obstacles, surface quality, confidence scores, and explicit `UNKNOWN` states for unverified data.
   - `CampusDataSeeder` automatically creates a 12-node, 18-segment **College Campus Pilot** graph and demo accounts on first startup.
2. **Pure Java Computer Vision (`VisionAnalysisService`)**
   - Loads an exported YOLO `.onnx` model via **ONNX Runtime** when placed at `./models/pathway_yolo.onnx`.
   - Includes a built-in pure-Java `BufferedImage` visual feature analyzer fallback (`JAVA_IMAGE_HEURISTIC`) so image scanning works immediately without Python.
   - Flags low-confidence detections (`< 0.55`) so they are never treated as confirmed facts.
3. **Accessibility Scoring (`AccessibilityScoringService`)**
   - Computes `Segment Cost = Distance Cost + Accessibility Penalties + Uncertainty Penalty` tailored to user mobility profiles (`WHEELCHAIR`, `STEP_FREE`, `VISUAL_IMPAIRMENT`, `ELDERLY_CAREFUL`, `GENERAL_PEDESTRIAN`).
4. **Graph Route Recommendation (`RoutePlanningService`)**
   - Implements both **A\*** (with Haversine distance heuristic) and **Dijkstra's** algorithm.
   - Compares the accessibility-aware route against a traditional shortest-distance baseline.
5. **Interactive Web UI (`src/main/resources/static/index.html`)**
   - Leaflet map with color-coded paths, route comparison, browser Web Speech API voice guidance, image upload scanner, pathway barrier reporting, **OpenStreetMap college importer**, and evaluation metrics dashboard.
   - English-only route guidance, plus a heading-aware GPS arrow that follows the user.
   - Offline app shell and saved campus graph: after opening the app while online once, the saved campus map can be used to calculate routes and follow GPS without a connection. Map tiles are cached only after they have been viewed; vision analysis, reports, importing campus data, and evaluation feedback still require the server/network.

## Prerequisites

- **Java 21**
- **MySQL 8+** running on `localhost:3306` with username `root` and password `root` (configured in `src/main/resources/application.properties`; database `path_accessibility_ai` is auto-created if missing).

## How to Run

1. Open a terminal in the project folder:
   ```powershell
   cd c:\Users\Priyanka\Downloads\path-accessibility-ai
   ```
2. Make sure nothing else is already using port `8080` (stop any earlier `PathAccessibilityAiApplication` run in your IDE first).
3. Run the application with the Maven Wrapper:
   ```powershell
   .\mvnw spring-boot:run
   ```
   *(Or run `PathAccessibilityAiApplication.java` directly from IntelliJ / VS Code / Eclipse.)*
4. Open your browser to:
   - **Web App**: `http://localhost:8080`
   - **Health Check**: `http://localhost:8080/api/test`

For offline use, open the app online first and allow the service worker to finish installing. The local campus graph and app assets will then be available offline in the same browser. Map tiles are cached only after they have been viewed. GPS permission must be granted. Spoken guidance is English-only and requires an English speech voice installed in the browser/device; offline speech availability depends on that voice supporting offline synthesis.

## How to Customize for Your Exact College

1. Open the **Reports & Campus Map** tab.
2. Under **Import Real College Map from OpenStreetMap**, enter your college name (or center latitude/longitude) and click **Import College from OpenStreetMap** — or add your college buildings and pathways manually using **Add Campus Building / Junction** and **Connect Two Nodes With a Path Segment**.
3. *(Optional)* To use a custom trained YOLO model in Java, export it to ONNX (`model.export(format="onnx")`) and place it at `./models/pathway_yolo.onnx`.

## Running Tests

```powershell
.\mvnw test
```
