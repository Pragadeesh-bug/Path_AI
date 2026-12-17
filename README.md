# Path Accessibility AI (Java 21 + Spring Boot + MySQL)

An AI-powered assistive pedestrian route detection and recommendation system built using **Java 21, Spring Boot 4.2.0, MySQL, ONNX Runtime, and Leaflet.js**.

## Key Implemented Modules

1. **Pedestrian Campus Graph & Database (MySQL + Spring Data JPA)**
   - `CampusNode` and `PathSegment` store buildings, junctions, stairs, ramps, crossings, obstacles, surface quality, confidence scores, and explicit `UNKNOWN` states for unverified data.
   - `CampusDataSeeder` automatically creates a 12-node, 18-segment **College Campus Pilot** graph and demo accounts on first startup.

2. **Pure Java Computer Vision (`VisionAnalysisService`)**
   - Loads an exported YOLO `.onnx` model through ONNX Runtime when placed at `./models/pathway_yolo.onnx`.
   - Includes a built-in pure-Java `BufferedImage` visual feature analyzer fallback (`JAVA_IMAGE_HEURISTIC`), allowing image scanning without Python.
   - Flags low-confidence detections (`< 0.55`) so they are never treated as confirmed facts.

3. **Accessibility Scoring (`AccessibilityScoringService`)**
   - Computes segment cost using distance cost, accessibility penalties, and uncertainty penalties.
   - Supports mobility profiles: `WHEELCHAIR`, `STEP_FREE`, `VISUAL_IMPAIRMENT`, `ELDERLY_CAREFUL`, and `GENERAL_PEDESTRIAN`.

4. **Graph Route Recommendation (`RoutePlanningService`)**
   - Implements A* (with Haversine distance heuristic) and Dijkstra's algorithm.
   - Compares accessibility-aware routes against traditional shortest-distance routes.

5. **Interactive Web UI (`src/main/resources/static/index.html`)**
   - Leaflet map with color-coded paths and route comparison.
   - Browser Web Speech API voice guidance.
   - Image upload scanner and pathway barrier reporting.
   - OpenStreetMap college importer.
   - Evaluation metrics dashboard.
   - English-only route guidance and a heading-aware GPS arrow that follows the user.
   - Offline app shell and saved campus graph for offline route calculation and GPS navigation.

## Prerequisites

- **Java 21**
- **MySQL 8+** running on `localhost:3306`.
- MySQL username: `root`
- MySQL password: `root`
- Database: `path_accessibility_ai` (auto-created if missing).

Database settings are configured in `src/main/resources/application.properties`.

## How to Run

1. Open a terminal in the project folder:

   ```powershell
   cd C:\Users\Priyanka\Downloads\path-accessibility-ai
   ```

2. Ensure port `8080` is available. Stop any previous application instance if necessary.

3. Start the application using the Maven Wrapper:

   ```powershell
   .\mvnw spring-boot:run
   ```

   Alternatively, run `PathAccessibilityAiApplication.java` directly from IntelliJ, VS Code, or Eclipse.

4. Open the application in your browser:

   - **Web App:** http://localhost:8080
   - **Health Check:** http://localhost:8080/api/test

## Offline Usage

- Open the application online once and allow the service worker to finish installing.
- The saved campus graph and application assets can then be used offline in the same browser.
- Map tiles are cached only after they have been viewed.
- GPS permission must be granted.
- Spoken guidance is English-only and requires an English speech voice installed on the browser/device.
- Offline speech availability depends on whether the installed voice supports offline synthesis.
- Vision analysis, reports, campus importing, and evaluation feedback still require the server/network.

## How to Customize for Your College

1. Open the **Reports & Campus Map** tab.
2. Under **Import Real College Map from OpenStreetMap**, enter your college name or center latitude/longitude.
3. Click **Import College from OpenStreetMap**.
4. Alternatively, manually add buildings and junctions using **Add Campus Building / Junction** and connect them using **Connect Two Nodes With a Path Segment**.
5. To use a custom-trained YOLO model, export it to ONNX:

   ```python
   model.export(format="onnx")
   ```

6. Place the exported model at:

   ```text
   ./models/pathway_yolo.onnx
   ```

## Running Tests

Execute the following command:

```powershell
.\mvnw test
```