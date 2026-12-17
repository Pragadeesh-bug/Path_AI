const state = {
    graph: { campusName: '', mapMode: 'IMAGE', mapImageUrl: null, imageWidth: 1248, imageHeight: 832, nodes: [], segments: [] },
    lastEvaluationLogId: null,
    lastRouteSteps: [],
    lastVoiceDirections: [],
    map: null,
    currentMapMode: null,
    layers: {
        overlay: null,
        segments: null,
        nodes: null,
        baseline: null,
        recommended: null,
        gps: null
    },
    nav: {
        watchId: null,
        followUser: true,
        gpsMarker: null,
        anchorGeo: null,
        anchorMap: null,
        lastGeoPos: null,
        lastMapPos: null,
        trailPoints: [],
        gpsTrail: null,
        lastBearing: 0,
        lastSpokenStepIdx: -1
    }
};

const UI_TEXT = {
    findRoute: 'Find Accessible Route',
    clear: 'Clear',
    speak: '🔊 Speak Directions',
    stopVoice: '⏹ Stop Voice',
    liveGps: '📍 Live GPS Follow',
    stopGps: '⏹ Stop GPS',
    follow: '🎯 Follow',
    meters: 'meters',
    turns: {
        TURN_LEFT: '⬅ Turn Left',
        SLIGHT_LEFT: '↖ Keep Left',
        SHARP_LEFT: '↩ Sharp Left',
        TURN_RIGHT: '➡ Turn Right',
        SLIGHT_RIGHT: '↗ Keep Right',
        SHARP_RIGHT: '↪ Sharp Right',
        START: '🚩 Start',
        STRAIGHT: '⬆ Go Straight'
    }
};

document.addEventListener('DOMContentLoaded', () => {
    updateConnectivityStatus();
    window.addEventListener('online', updateConnectivityStatus);
    window.addEventListener('offline', updateConnectivityStatus);
    if ('serviceWorker' in navigator) {
        navigator.serviceWorker.register('/service-worker.js').catch(err => {
            console.error('Offline support could not be enabled:', err);
        });
    }
    bindEvents();
    loadCampusGraph();
    loadVisionStatus();
    loadRecentObservations();
    loadReports();
    loadEvaluationDashboard();
});

function ensureMapForMode(graph) {
    const mode = graph.mapMode || 'GEO';
    if (state.map && state.currentMapMode === mode) {
        return;
    }
    if (state.map) {
        state.map.remove();
        state.map = null;
    }

    state.currentMapMode = mode;
    if (mode === 'IMAGE') {
        const w = graph.imageWidth || 1248;
        const h = graph.imageHeight || 832;
        const bounds = [[0, 0], [h, w]];
        state.map = L.map('map', {
            crs: L.CRS.Simple,
            minZoom: -1.5,
            maxZoom: 2.5,
            zoomSnap: 0.25
        });
        state.layers.overlay = L.imageOverlay(graph.mapImageUrl || '/images/college-campus-map.jpg', bounds).addTo(state.map);
        state.map.fitBounds(bounds);
    } else {
        state.map = L.map('map').setView([12.9726, 77.5955], 17);
        state.layers.overlay = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 20,
            attribution: '&copy; OpenStreetMap contributors'
        }).addTo(state.map);
    }

    state.layers.segments = L.layerGroup().addTo(state.map);
    state.layers.baseline = L.layerGroup().addTo(state.map);
    state.layers.recommended = L.layerGroup().addTo(state.map);
    state.layers.nodes = L.layerGroup().addTo(state.map);
    state.layers.gps = L.layerGroup().addTo(state.map);

    state.map.on('dragstart', () => {
        state.nav.followUser = false;
    });

    state.map.on('click', (e) => {
        const latEl = document.getElementById('nodeLatInput');
        const lngEl = document.getElementById('nodeLngInput');
        if (latEl && lngEl) {
            latEl.value = e.latlng.lat.toFixed(2);
            lngEl.value = e.latlng.lng.toFixed(2);
        }
    });
}

function bindEvents() {
    document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
            document.querySelectorAll('.tab-panel').forEach(p => p.classList.remove('active'));
            btn.classList.add('active');
            document.getElementById(btn.dataset.tab).classList.add('active');
            if (btn.dataset.tab === 'route-tab' && state.map) {
                setTimeout(() => state.map.invalidateSize(), 150);
            }
            if (btn.dataset.tab === 'eval-tab') {
                loadEvaluationDashboard();
            }
        });
    });

    document.getElementById('profileSelect').addEventListener('change', syncProfileCheckboxes);
    document.getElementById('startNodeSelect').addEventListener('change', renderMapNodes);
    document.getElementById('endNodeSelect').addEventListener('change', renderMapNodes);
    document.getElementById('findRouteBtn').addEventListener('click', findAccessibleRoute);
    document.getElementById('clearRouteBtn').addEventListener('click', clearActiveRoute);
    document.getElementById('speakRouteBtn').addEventListener('click', speakRoute);
    document.getElementById('stopVoiceBtn').addEventListener('click', stopVoicePlayback);
    document.getElementById('startLiveGpsBtn').addEventListener('click', startLiveGpsNavigation);
    document.getElementById('stopNavBtn').addEventListener('click', stopNavigation);
    document.getElementById('recenterGpsBtn').addEventListener('click', () => {
        state.nav.followUser = true;
        if (state.nav.lastMapPos && state.map) {
            state.map.panTo(state.nav.lastMapPos, { animate: true });
        }
    });
    document.getElementById('submitRouteFeedbackBtn').addEventListener('click', submitRouteFeedback);

    document.getElementById('visionForm').addEventListener('submit', analyzePathwayImage);
    document.getElementById('useGpsBtn').addEventListener('click', fillCurrentGps);

    document.getElementById('reportForm').addEventListener('submit', submitReport);
    document.getElementById('osmImportForm').addEventListener('submit', importOsmCampus);
    document.getElementById('addNodeForm').addEventListener('submit', addCampusNode);
    document.getElementById('addSegmentForm').addEventListener('submit', addPathSegment);
    document.getElementById('refreshEvalBtn').addEventListener('click', loadEvaluationDashboard);
}

function syncProfileCheckboxes() {
    const p = document.getElementById('profileSelect').value;
    document.getElementById('avoidStairsCheck').checked = ['WHEELCHAIR', 'STEP_FREE', 'ELDERLY_CAREFUL'].includes(p);
    document.getElementById('preferRampsCheck').checked = ['WHEELCHAIR', 'STEP_FREE'].includes(p);
    document.getElementById('avoidUnevenCheck').checked = p !== 'GENERAL_PEDESTRIAN';
    document.getElementById('avoidUnknownCheck').checked = ['WHEELCHAIR', 'VISUAL_IMPAIRMENT'].includes(p);
}

async function apiFetch(url, options = {}) {
    const headers = new Headers(options.headers || {});
    const resp = await fetch(url, { ...options, headers });
    const text = await resp.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch { data = { message: text }; }
    if (!resp.ok) {
        throw new Error(data.error || data.message || `HTTP ${resp.status}`);
    }
    return data;
}

async function loadCampusGraph() {
    try {
        const graph = await apiFetch('/api/campus/graph');
        localStorage.setItem('pa_graph_v1', JSON.stringify(graph));
        state.graph = graph;
        document.getElementById('campusTitle').textContent = graph.campusName || 'College Campus Master Plan';
        ensureMapForMode(graph);
        populateSelectors();
        renderMapGraph();
    } catch (err) {
        const cached = localStorage.getItem('pa_graph_v1');
        if (!cached) {
            showToast('Failed to load campus graph: ' + err.message);
            return;
        }
        try {
            const graph = JSON.parse(cached);
            state.graph = graph;
            document.getElementById('campusTitle').textContent = graph.campusName || 'College Campus Master Plan';
            ensureMapForMode(graph);
            populateSelectors();
            renderMapGraph();
            updateConnectivityStatus();
        } catch (cacheError) {
            showToast('Could not restore the saved campus map: ' + cacheError.message);
        }
    }
}

function populateSelectors() {
    const allNodes = state.graph.nodes || [];
    const placeNodes = allNodes.filter(n => n.category !== 'JUNCTION');
    const segs = state.graph.segments || [];

    const placeOptions = placeNodes.map(n => `<option value="${n.id}">${escapeHtml(n.name)} (${n.category})</option>`).join('');
    ['startNodeSelect', 'endNodeSelect'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.innerHTML = placeOptions;
    });

    const allOptions = allNodes.map(n => `<option value="${n.id}">${escapeHtml(n.name)} (${n.category})</option>`).join('');
    ['segStartSelect', 'segEndSelect'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.innerHTML = allOptions;
    });

    if (placeNodes.length >= 2) {
        const gate = placeNodes.find(n => n.code === 'MAIN_GATE');
        const som = placeNodes.find(n => n.code === 'SOM_16');
        document.getElementById('startNodeSelect').value = gate ? String(gate.id) : String(placeNodes[0].id);
        document.getElementById('endNodeSelect').value = som ? String(som.id) : String(placeNodes[Math.min(4, placeNodes.length - 1)].id);
    }

    const segOptions = segs.map(s => `<option value="${s.id}">${escapeHtml(s.name)} (${s.distanceMeters}m)</option>`).join('');
    document.getElementById('reportSegmentSelect').innerHTML = segOptions;
    document.getElementById('visionSegmentSelect').innerHTML =
        `<option value="">-- Standalone Observation (No Segment) --</option>` + segOptions;
}

function renderMapGraph() {
    state.layers.segments.clearLayers();
    state.layers.baseline.clearLayers();
    state.layers.recommended.clearLayers();

    (state.graph.segments || []).forEach(seg => {
        const color = segmentColor(seg);
        const pts = (seg.pathPoints && seg.pathPoints.length >= 2)
            ? seg.pathPoints
            : [[seg.startLat, seg.startLng], [seg.endLat, seg.endLng]];

        const line = L.polyline(pts, {
            color,
            weight: 4,
            opacity: 0.55
        });
        const stairsTxt = seg.hasStairs === null ? 'UNKNOWN' : (seg.hasStairs ? 'Yes' : 'No');
        const rampTxt = seg.hasRamp === null ? 'UNKNOWN' : (seg.hasRamp ? 'Yes' : 'No');
        line.bindPopup(`
            <strong>${escapeHtml(seg.name)}</strong><br>
            Distance: ${seg.distanceMeters} m<br>
            Status: <b>${seg.verificationStatus}</b> (${Math.round(seg.confidenceScore * 100)}% conf.)<br>
            Stairs: ${stairsTxt} · Ramp: ${rampTxt}<br>
            Surface: ${seg.surfaceQuality}<br>
            <small>${escapeHtml(seg.notes || '')}</small>
        `);
        line.addTo(state.layers.segments);
    });

    renderMapNodes();

    if (state.currentMapMode === 'IMAGE') {
        const w = state.graph.imageWidth || 1248;
        const h = state.graph.imageHeight || 832;
        state.map.fitBounds([[0, 0], [h, w]], { padding: [10, 10] });
    } else {
        const bounds = (state.graph.nodes || []).map(n => [n.latitude, n.longitude]);
        if (bounds.length > 0) {
            state.map.fitBounds(bounds, { padding: [30, 30] });
        }
    }
}

function shortMapLabel(name) {
    if (!name) return '';
    const dotMatch = name.match(/^(\d+[A-Z]*)\.\s*(.+)$/);
    if (dotMatch) {
        const shortWord = dotMatch[2].split(/\s+/)[0];
        return `${dotMatch[1]}. ${shortWord}`;
    }
    return name.length > 14 ? name.slice(0, 14) + '…' : name;
}

function renderMapNodes() {
    if (!state.layers.nodes) return;
    state.layers.nodes.clearLayers();

    const startId = Number(document.getElementById('startNodeSelect')?.value || 0);
    const endId = Number(document.getElementById('endNodeSelect')?.value || 0);

    (state.graph.nodes || []).forEach(node => {
        if (node.category === 'JUNCTION') {
            // Keep road junctions unobtrusive on the map
            L.circleMarker([node.latitude, node.longitude], {
                radius: 2.5,
                fillColor: '#475569',
                color: '#ffffff',
                weight: 1,
                fillOpacity: 0.7
            }).bindTooltip(node.name, { direction: 'top' }).addTo(state.layers.nodes);
            return;
        }

        const isStart = node.id === startId;
        const isEnd = node.id === endId;
        const pinClass = isStart ? 'pin-start' : (isEnd ? 'pin-end' : '');
        const prefix = isStart ? 'START: ' : (isEnd ? 'END: ' : '');
        const label = prefix + shortMapLabel(node.name);

        const marker = L.marker([node.latitude, node.longitude], {
            icon: L.divIcon({
                className: '',
                html: `<div class="campus-pin ${pinClass}">${escapeHtml(label)}</div>`,
                iconSize: null,
                iconAnchor: [24, 9]
            })
        });

        marker.bindPopup(`
            <strong>${escapeHtml(node.name)}</strong> (${node.category})<br>
            Accessible Entrance: ${node.accessibleEntrance === null ? 'UNKNOWN' : (node.accessibleEntrance ? 'Yes' : 'No')}<br>
            <small>${escapeHtml(node.description || '')}</small><br>
            <div style="margin-top:6px;display:flex;gap:6px;">
                <button onclick="setRouteNode('start', ${node.id})">Set Start</button>
                <button onclick="setRouteNode('end', ${node.id})">Set End</button>
            </div>
        `);
        marker.addTo(state.layers.nodes);
    });
}

window.setRouteNode = (which, nodeId) => {
    const id = which === 'start' ? 'startNodeSelect' : 'endNodeSelect';
    document.getElementById(id).value = String(nodeId);
    state.map.closePopup();
    renderMapNodes();
};

function updateConnectivityStatus() {
    const status = document.getElementById('connectivityStatus');
    if (!status) return;
    status.textContent = navigator.onLine
        ? 'Online. This campus map will be saved for offline route planning; map tiles are available offline only after they have loaded once.'
        : 'Offline mode. Cached campus routes and GPS follow are available; online reports, scans, and map tiles not yet viewed are unavailable.';
    status.classList.toggle('offline', !navigator.onLine);
}

function clearActiveRoute() {
    stopNavigation();
    state.layers.baseline.clearLayers();
    state.layers.recommended.clearLayers();
    state.lastEvaluationLogId = null;
    state.lastRouteSteps = [];
    state.lastVoiceDirections = [];
    document.getElementById('routeResults').classList.add('hidden');
    stopVoicePlayback();
    renderMapNodes();
}

function segmentColor(seg) {
    if (seg.isBlocked || seg.hasStairs === true || seg.surfaceQuality === 'POTHOLED') {
        return '#dc2626';
    }
    if (seg.verificationStatus === 'UNKNOWN' || seg.verificationStatus === 'PARTIAL'
        || seg.surfaceQuality === 'UNKNOWN' || seg.surfaceQuality === 'UNEVEN' || seg.hasObstacle) {
        return '#d97706';
    }
    return '#16a34a';
}

async function findAccessibleRoute() {
    const payload = {
        startNodeId: Number(document.getElementById('startNodeSelect').value),
        endNodeId: Number(document.getElementById('endNodeSelect').value),
        profileType: document.getElementById('profileSelect').value,
        algorithm: 'ASTAR',
        language: 'EN',
        avoidStairs: document.getElementById('avoidStairsCheck').checked,
        preferRamps: document.getElementById('preferRampsCheck').checked,
        avoidUnevenSurface: document.getElementById('avoidUnevenCheck').checked,
        avoidUnknownSegments: document.getElementById('avoidUnknownCheck').checked
    };

    try {
        const res = await apiFetch('/api/routes/recommend', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        renderRouteComparison(res);
    } catch (err) {
        if (navigator.onLine && !(err instanceof TypeError)) {
            showToast(err.message);
            return;
        }
        if (!state.graph.nodes.length || !state.graph.segments.length) {
            showToast('Route service unavailable and no cached campus graph is available: ' + err.message);
            return;
        }
        const res = buildOfflineRouteComparison(payload);
        renderRouteComparison(res);
        showToast('Using the saved campus graph for offline routing. Route feedback is unavailable offline.');
    }
}

function buildOfflineRouteComparison(request) {
    const accessible = computeOfflineRoute(request, true);
    const baseline = computeOfflineRoute(request, false);
    return {
        evaluationLogId: null,
        accessibleRoute: accessible,
        shortestBaselineRoute: baseline,
        comparisonSummary: 'Offline route calculated from the last saved campus map. Evaluation and feedback require a connection.'
    };
}

function computeOfflineRoute(request, accessibilityAware) {
    const nodes = state.graph.nodes || [];
    const segments = state.graph.segments || [];
    const startId = Number(request.startNodeId);
    const endId = Number(request.endNodeId);
    const nodeById = new Map(nodes.map(node => [Number(node.id), node]));
    const distance = new Map(nodes.map(node => [Number(node.id), Infinity]));
    const previous = new Map();
    const pending = new Set(nodes.map(node => Number(node.id)));
    distance.set(startId, 0);

    while (pending.size) {
        let current = null;
        for (const id of pending) {
            if (current === null || distance.get(id) < distance.get(current)) current = id;
        }
        if (current === null || !Number.isFinite(distance.get(current)) || current === endId) break;
        pending.delete(current);

        segments.forEach(segment => {
            const from = Number(segment.startNodeId);
            const to = Number(segment.endNodeId);
            let neighbor = null;
            let reversed = false;
            if (from === current) neighbor = to;
            else if (segment.bidirectional !== false && to === current) {
                neighbor = from;
                reversed = true;
            }
            if (neighbor === null || !pending.has(neighbor)) return;
            const cost = offlineSegmentCost(segment, request, accessibilityAware);
            const candidate = distance.get(current) + cost.total;
            if (candidate < distance.get(neighbor)) {
                distance.set(neighbor, candidate);
                previous.set(neighbor, { nodeId: current, segment, reversed, cost });
            }
        });
    }

    const route = [];
    let cursor = endId;
    while (cursor !== startId && previous.has(cursor)) {
        const edge = previous.get(cursor);
        route.unshift({ ...edge, toNodeId: cursor });
        cursor = edge.nodeId;
    }
    const found = cursor === startId && (startId !== endId || nodes.some(n => Number(n.id) === startId));
    if (!found) {
        return {
            found: false, language: 'EN', message: 'No connected path was found in the saved campus map.',
            totalDistanceMeters: 0, totalCost: 0, totalAccessibilityPenalty: 0,
            totalUncertaintyPenalty: 0, estimatedWalkMinutes: 0, unverifiedSegmentsCount: 0,
            barrierWarningsCount: 0, steps: [], simpleVoiceDirections: [],
            overallWarnings: [], disclaimer: 'Offline routing uses the last saved campus data; verify pathway conditions before travel.'
        };
    }

    let priorBearing = null;
    const steps = route.map((edge, index) => {
        const segment = edge.segment;
        const fromNode = nodeById.get(edge.nodeId);
        const toNode = nodeById.get(edge.toNodeId);
        const points = (segment.pathPoints && segment.pathPoints.length >= 2)
            ? segment.pathPoints.map(point => [Number(point[0]), Number(point[1])])
            : [[segment.startLat, segment.startLng], [segment.endLat, segment.endLng]];
        if (edge.reversed) points.reverse();
        const bearing = computeBearingDeg(points[0][0], points[0][1], points[points.length - 1][0], points[points.length - 1][1]);
        const turnDirection = priorBearing === null ? 'START' : offlineTurnDirection(priorBearing, bearing);
        priorBearing = bearing;
        const stepNumber = index + 1;
        const instruction = offlineInstruction(turnDirection, Math.round(Number(segment.distanceMeters) || 0));
        return {
            stepNumber, segmentId: segment.id, segmentName: segment.name,
            fromNodeId: fromNode.id, fromNodeName: fromNode.name, fromLat: fromNode.latitude, fromLng: fromNode.longitude,
            toNodeId: toNode.id, toNodeName: toNode.name, toLat: toNode.latitude, toLng: toNode.longitude,
            distanceMeters: Number(segment.distanceMeters) || 0,
            segmentCost: edge.cost.total, accessibilityPenalty: edge.cost.accessibility,
            uncertaintyPenalty: edge.cost.uncertainty, hasStairs: segment.hasStairs,
            hasRamp: segment.hasRamp, hasObstacle: segment.hasObstacle, isBlocked: segment.isBlocked,
            surfaceQuality: segment.surfaceQuality, verificationStatus: segment.verificationStatus,
            confidenceScore: segment.confidenceScore, suitability: edge.cost.suitability,
            turnDirection, warnings: edge.cost.warnings, pathPoints: points, instruction
        };
    });

    const totalDistanceMeters = steps.reduce((sum, step) => sum + step.distanceMeters, 0);
    const totalAccessibilityPenalty = steps.reduce((sum, step) => sum + step.accessibilityPenalty, 0);
    const totalUncertaintyPenalty = steps.reduce((sum, step) => sum + step.uncertaintyPenalty, 0);
    const warnings = [...new Set(steps.flatMap(step => step.warnings))];
    return {
        found: true, language: 'EN', message: 'Offline route available.',
        totalDistanceMeters: Math.round(totalDistanceMeters * 10) / 10,
        totalCost: Math.round((totalDistanceMeters + totalAccessibilityPenalty + totalUncertaintyPenalty) * 100) / 100,
        totalAccessibilityPenalty, totalUncertaintyPenalty,
        estimatedWalkMinutes: Math.max(1, Math.round(totalDistanceMeters / 75)),
        unverifiedSegmentsCount: steps.filter(step => step.suitability === 'UNVERIFIED').length,
        barrierWarningsCount: warnings.length, steps,
        simpleVoiceDirections: [`Start at ${nodeById.get(startId).name}.`, ...steps.map(step => step.instruction),
            `You reached ${nodeById.get(endId).name}.`],
        overallWarnings: warnings,
        disclaimer: 'Offline route uses cached campus data. Conditions may have changed; verify the route before travel.'
    };
}

function offlineSegmentCost(segment, request, accessibilityAware) {
    const distance = Math.max(1, Number(segment.distanceMeters) || 1);
    let accessibility = 0;
    let uncertainty = 0;
    const warnings = [];
    let unsuitable = false;
    if (accessibilityAware) {
        if (segment.isBlocked === true) {
            accessibility += 5000;
            unsuitable = true;
            warnings.push('Pathway reported as blocked or under obstruction');
        }
        if (segment.hasStairs === true) {
            accessibility += request.avoidStairs ? (request.profileType === 'WHEELCHAIR' ? 4000 : 1800) : 35;
            warnings.push('Contains stairs');
            if (request.avoidStairs) unsuitable = true;
        } else if (segment.hasStairs == null) uncertainty += request.avoidUnknownSegments ? 140 : 50;
        if (request.preferRamps && segment.hasCrossing === true && segment.hasRamp === false) accessibility += 180;
        else if (request.preferRamps && segment.hasRamp == null) uncertainty += request.avoidUnknownSegments ? 70 : 25;
        if (segment.hasObstacle === true) accessibility += request.profileType === 'VISUAL_IMPAIRMENT' ? 650 : 420;
        else if (segment.hasObstacle == null) uncertainty += 30;
        if (segment.hasCrossing === true && ['VISUAL_IMPAIRMENT', 'ELDERLY_CAREFUL'].includes(request.profileType)) accessibility += 90;
        if (segment.surfaceQuality === 'MODERATE' && request.avoidUnevenSurface) accessibility += 45;
        if (segment.surfaceQuality === 'UNEVEN' && request.avoidUnevenSurface) accessibility += request.profileType === 'WHEELCHAIR' ? 520 : 260;
        if (segment.surfaceQuality === 'POTHOLED') accessibility += request.avoidUnevenSurface ? 900 : 120;
        if (segment.surfaceQuality === 'UNKNOWN' || !segment.surfaceQuality) uncertainty += request.avoidUnknownSegments ? 160 : 60;
        if (segment.verificationStatus === 'UNKNOWN' || !segment.verificationStatus) uncertainty += request.avoidUnknownSegments ? 180 : 75;
        else if (segment.verificationStatus === 'PARTIAL' || Number(segment.confidenceScore) < 0.55) uncertainty += request.avoidUnknownSegments ? 95 : 40;
        if (segment.slopeVerified !== true || segment.widthVerified !== true) uncertainty += 15;
        if (segment.isBlocked === true) warnings.push('Blocked path');
        if (segment.hasObstacle === true) warnings.push('Obstacle on path');
        if (segment.surfaceQuality === 'POTHOLED' || segment.surfaceQuality === 'UNEVEN') warnings.push('Uneven or damaged surface');
    }
    const total = distance + accessibility + uncertainty;
    const suitability = unsuitable ? 'UNSUITABLE'
        : segment.verificationStatus === 'UNKNOWN' || segment.surfaceQuality === 'UNKNOWN' ? 'UNVERIFIED'
            : accessibility > 80 || warnings.length ? 'CAUTION' : 'SUITABLE';
    return { total, accessibility, uncertainty, warnings, suitability };
}

function offlineTurnDirection(previousBearing, bearing) {
    const delta = ((bearing - previousBearing + 540) % 360) - 180;
    if (delta > 150) return 'SHARP_RIGHT';
    if (delta > 30) return 'TURN_RIGHT';
    if (delta > 12) return 'SLIGHT_RIGHT';
    if (delta < -150) return 'SHARP_LEFT';
    if (delta < -30) return 'TURN_LEFT';
    if (delta < -12) return 'SLIGHT_LEFT';
    return 'STRAIGHT';
}

function offlineInstruction(direction, meters) {
    const phrases = {
        TURN_LEFT: 'Turn left',
        SLIGHT_LEFT: 'Keep left',
        SHARP_LEFT: 'Turn sharp left',
        TURN_RIGHT: 'Turn right',
        SLIGHT_RIGHT: 'Keep right',
        SHARP_RIGHT: 'Turn sharp right',
        START: 'Go straight',
        STRAIGHT: 'Go straight'
    };
    return `${phrases[direction] || phrases.STRAIGHT} ${meters} meters.`;
}

function turnIcon(dir) {
    const t = UI_TEXT.turns;
    return t[dir] || t.STRAIGHT;
}

function renderRouteComparison(res) {
    const acc = res.accessibleRoute;
    const base = res.shortestBaselineRoute;
    state.lastEvaluationLogId = res.evaluationLogId;
    state.lastRouteSteps = acc.steps || [];
    state.lastVoiceDirections = acc.simpleVoiceDirections || [];

    document.getElementById('routeResults').classList.remove('hidden');
    document.getElementById('accDistance').textContent = acc.found ? `${acc.totalDistanceMeters} m` : 'No path';
    document.getElementById('accMeta').textContent = acc.found
        ? `Cost ${acc.totalCost} · ~${acc.estimatedWalkMinutes} min · ${acc.unverifiedSegmentsCount} unknown`
        : acc.message;

    document.getElementById('baseDistance').textContent = base.found ? `${base.totalDistanceMeters} m` : 'No path';
    document.getElementById('baseMeta').textContent = base.found
        ? `Barrier penalty ${base.totalAccessibilityPenalty}`
        : '';

    document.getElementById('comparisonSummary').textContent = res.comparisonSummary;
    document.getElementById('routeDisclaimer').textContent = acc.disclaimer || '';

    const warnBox = document.getElementById('overallWarningsBox');
    if (acc.overallWarnings && acc.overallWarnings.length > 0) {
        warnBox.classList.remove('hidden');
        warnBox.innerHTML = '<strong>Route Warnings:</strong> ' + acc.overallWarnings.map(escapeHtml).join(' · ');
    } else {
        warnBox.classList.add('hidden');
    }

    const unit = UI_TEXT.meters;
    document.getElementById('routeStepsList').innerHTML = (acc.steps || []).map(step => `
        <li>
            <div style="display:flex;justify-content:space-between;align-items:center;gap:6px;">
                <strong>${turnIcon(step.turnDirection)} · ${Math.round(step.distanceMeters)} ${unit}</strong>
                <span class="badge badge-${step.suitability}">${step.suitability}</span>
            </div>
            <div style="margin-top:2px;">${escapeHtml(step.instruction)}</div>
            <small class="muted">${escapeHtml(step.segmentName)} · Penalty: ${step.accessibilityPenalty} · Uncertainty: ${step.uncertaintyPenalty}</small>
        </li>
    `).join('');

    state.layers.baseline.clearLayers();
    state.layers.recommended.clearLayers();
    renderMapNodes();

    const flattenStepCoords = (steps) => {
        const coords = [];
        steps.forEach(s => {
            const pts = (s.pathPoints && s.pathPoints.length >= 2)
                ? s.pathPoints
                : [[s.fromLat, s.fromLng], [s.toLat, s.toLng]];
            pts.forEach((pt, idx) => {
                if (coords.length > 0 && idx === 0) {
                    const last = coords[coords.length - 1];
                    if (Math.abs(last[0] - pt[0]) < 0.01 && Math.abs(last[1] - pt[1]) < 0.01) {
                        return;
                    }
                }
                coords.push(pt);
            });
        });
        return coords;
    };

    if (base.found && base.steps.length > 0) {
        L.polyline(flattenStepCoords(base.steps), {
            color: '#64748b',
            weight: 6,
            dashArray: '8, 8',
            opacity: 0.78
        }).addTo(state.layers.baseline);
    }
    if (acc.found && acc.steps.length > 0) {
        const poly = L.polyline(flattenStepCoords(acc.steps), {
            color: '#2563eb',
            weight: 7,
            opacity: 0.94
        }).addTo(state.layers.recommended);
        state.map.fitBounds(poly.getBounds(), { padding: [50, 50] });
    }
}

function matchingSpeechVoice(voices, targetLang) {
    const target = targetLang.toLowerCase();
    const baseLang = target.split('-')[0];
    return voices
        .filter(voice => voice.lang.toLowerCase().replace('_', '-').split('-')[0] === baseLang)
        .sort((a, b) => {
            const score = voice => (voice.localService ? 4 : 0)
                + (voice.lang.toLowerCase().replace('_', '-') === target ? 2 : 0)
                + (voice.default ? 1 : 0);
            return score(b) - score(a);
        })[0] || null;
}

function getSpeechVoices() {
    const synth = window.speechSynthesis;
    const loaded = synth.getVoices();
    if (loaded.length || !synth.addEventListener) return Promise.resolve(loaded);
    return new Promise(resolve => {
        let settled = false;
        let timeout;
        const finish = () => {
            if (settled) return;
            settled = true;
            clearTimeout(timeout);
            synth.removeEventListener('voiceschanged', finish);
            resolve(synth.getVoices());
        };
        synth.addEventListener('voiceschanged', finish, { once: true });
        timeout = setTimeout(finish, 1500);
    });
}

async function speakLines(lines) {
    if (!lines || !lines.length) {
        return;
    }
    if (!('speechSynthesis' in window)) {
        showToast('Browser voice synthesis is not supported.');
        return;
    }
    const targetLang = 'en-IN';
    const voices = await getSpeechVoices();
    const matchedVoice = matchingSpeechVoice(voices, targetLang);
    if (!matchedVoice || (!navigator.onLine && !matchedVoice.localService)) {
        const detail = matchedVoice
            ? 'The English voice requires a connection.'
            : 'No English speech voice is installed in this browser.';
        showToast(`${detail} Text directions remain available.`);
        return;
    }

    stopVoicePlayback();

    lines.forEach(line => {
        const utterance = new SpeechSynthesisUtterance(line);
        utterance.lang = targetLang;
        utterance.voice = matchedVoice;
        utterance.rate = 0.88;
        utterance.pitch = 1.0;
        window.speechSynthesis.speak(utterance);
    });
}

function stopVoicePlayback() {
    window.speechSynthesis?.cancel();
}

function speakRoute() {
    if (!('speechSynthesis' in window)) {
        showToast('Browser voice synthesis is not supported.');
        return;
    }
    const lines = state.lastVoiceDirections.length
        ? state.lastVoiceDirections
        : state.lastRouteSteps.map(s => s.instruction);
    if (!lines.length) {
        showToast('Compute a route first.');
        return;
    }
    speakLines(lines);
}

function createGpsArrowIcon(bearingDeg) {
    return L.divIcon({
        className: '',
        html: `
            <div class="gps-arrow-marker">
                <div class="gps-halo"></div>
                <svg class="gps-arrow-svg" viewBox="0 0 40 40" style="transform: rotate(${Math.round(bearingDeg)}deg);">
                    <circle cx="20" cy="20" r="17" fill="#ffffff" stroke="#1d4ed8" stroke-width="2.5"/>
                    <path d="M20 7 L30 29 L20 24 L10 29 Z" fill="#2563eb"/>
                </svg>
            </div>
        `,
        iconSize: [44, 44],
        iconAnchor: [22, 22]
    });
}

function updateGpsArrowPosition(mapLat, mapLng, bearingDeg, hudText, hudMeta, turnCode) {
    const lastTrailPoint = state.nav.trailPoints[state.nav.trailPoints.length - 1];
    const minTrailDistance = state.currentMapMode === 'IMAGE' ? 3.5 : 0.000025;
    if (!lastTrailPoint || Math.hypot(mapLat - lastTrailPoint[0], mapLng - lastTrailPoint[1]) >= minTrailDistance) {
        state.nav.trailPoints.push([mapLat, mapLng]);
        if (state.nav.trailPoints.length > 2000) state.nav.trailPoints.shift();
    }

    if (!state.nav.gpsTrail) {
        state.nav.gpsTrail = L.polyline(state.nav.trailPoints, {
            color: '#0ea5e9',
            weight: 5,
            opacity: 0.75,
            dashArray: '2, 7',
            lineCap: 'round'
        }).addTo(state.layers.gps);
    } else {
        state.nav.gpsTrail.setLatLngs(state.nav.trailPoints);
    }

    state.nav.lastMapPos = [mapLat, mapLng];
    state.nav.lastBearing = bearingDeg;

    if (!state.nav.gpsMarker) {
        state.nav.gpsMarker = L.marker([mapLat, mapLng], {
            icon: createGpsArrowIcon(bearingDeg),
            zIndexOffset: 1200
        }).addTo(state.layers.gps);
    } else {
        state.nav.gpsMarker.setLatLng([mapLat, mapLng]);
        state.nav.gpsMarker.setIcon(createGpsArrowIcon(bearingDeg));
    }

    if (state.nav.followUser && state.map) {
        state.map.panTo([mapLat, mapLng], { animate: true, duration: 0.4 });
    }

    const hud = document.getElementById('liveNavHud');
    hud.classList.remove('hidden');
    document.getElementById('navHudIcon').textContent = turnSymbolOnly(turnCode);
    document.getElementById('navHudText').textContent = hudText || '';
    document.getElementById('navHudMeta').textContent = hudMeta || '';
}

function turnSymbolOnly(dir) {
    switch (dir) {
        case 'TURN_LEFT': case 'SLIGHT_LEFT': case 'SHARP_LEFT': return '⬅';
        case 'TURN_RIGHT': case 'SLIGHT_RIGHT': case 'SHARP_RIGHT': return '➡';
        case 'START': return '🚩';
        default: return '⬆';
    }
}

function computeBearingDeg(fromLat, fromLng, toLat, toLng) {
    const dx = toLng - fromLng;
    const dy = toLat - fromLat;
    if (Math.abs(dx) < 1e-9 && Math.abs(dy) < 1e-9) return state.nav.lastBearing || 0;
    return (Math.atan2(dx, dy) * 180 / Math.PI + 360) % 360;
}

function findNearestStepIndex(mapLat, mapLng) {
    let bestIdx = 0;
    let bestDist = Infinity;
    state.lastRouteSteps.forEach((step, idx) => {
        const pts = (step.pathPoints && step.pathPoints.length) ? step.pathPoints : [[step.fromLat, step.fromLng]];
        pts.forEach(pt => {
            const d = Math.hypot(pt[0] - mapLat, pt[1] - mapLng);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = idx;
            }
        });
    });
    return bestIdx;
}

function startLiveGpsNavigation() {
    if (!navigator.geolocation) {
        showToast('GPS geolocation is not supported in this browser.');
        return;
    }
    stopNavigation();
    state.nav.followUser = true;
    state.nav.lastSpokenStepIdx = -1;
    state.nav.anchorGeo = null;
    state.nav.lastGeoPos = null;
    state.nav.trailPoints = [];
    document.getElementById('stopNavBtn').classList.remove('hidden');

    const startId = Number(document.getElementById('startNodeSelect').value);
    const startNode = (state.graph.nodes || []).find(n => n.id === startId) || (state.graph.nodes || [])[0];
    state.nav.anchorMap = startNode ? [startNode.latitude, startNode.longitude] : [100, 720];
    if (state.map && state.currentMapMode === 'IMAGE') {
        state.map.setView(state.nav.anchorMap, 0.75);
    }

    state.nav.watchId = navigator.geolocation.watchPosition(
        (pos) => {
            const lat = pos.coords.latitude;
            const lng = pos.coords.longitude;
            const acc = Math.round(pos.coords.accuracy || 0);

            let mapLat = lat;
            let mapLng = lng;
            if (state.currentMapMode === 'IMAGE') {
                if (!state.nav.anchorGeo) {
                    state.nav.anchorGeo = { lat, lng };
                }
                const dNorthM = (lat - state.nav.anchorGeo.lat) * 111320.0;
                const dEastM = (lng - state.nav.anchorGeo.lng) * 111320.0 * Math.cos(state.nav.anchorGeo.lat * Math.PI / 180.0);
                mapLat = state.nav.anchorMap[0] + dNorthM * 2.0;
                mapLng = state.nav.anchorMap[1] + dEastM * 2.0;
            }

            const previousGeo = state.nav.lastGeoPos;
            const hasHeading = Number.isFinite(pos.coords.heading);
            let bearing = hasHeading
                ? pos.coords.heading
                : (previousGeo
                    ? computeBearingDeg(previousGeo.lat, previousGeo.lng, lat, lng)
                    : (state.lastRouteSteps.length
                        ? computeBearingDeg(state.lastRouteSteps[0].fromLat, state.lastRouteSteps[0].fromLng,
                            state.lastRouteSteps[0].toLat, state.lastRouteSteps[0].toLng)
                        : 0));
            state.nav.lastGeoPos = { lat, lng };

            let hudText = 'GPS Active';
            let turnCode = 'STRAIGHT';
            if (state.lastRouteSteps.length > 0) {
                const stepIdx = findNearestStepIndex(mapLat, mapLng);
                const step = state.lastRouteSteps[stepIdx];
                hudText = step.instruction;
                turnCode = step.turnDirection;
                if (stepIdx !== state.nav.lastSpokenStepIdx) {
                    state.nav.lastSpokenStepIdx = stepIdx;
                    speakLines([step.instruction]);
                }
            }

            updateGpsArrowPosition(
                mapLat,
                mapLng,
                bearing,
                hudText,
                `GPS ±${acc}m · ${lat.toFixed(5)}, ${lng.toFixed(5)}`,
                turnCode
            );
        },
        (err) => {
            showToast('GPS error: ' + err.message + '. Check location permission and GPS availability.');
            stopNavigation();
        },
        { enableHighAccuracy: true, maximumAge: 0, timeout: 20000 }
    );
}

function stopNavigation() {
    if (state.nav.watchId !== null) {
        navigator.geolocation.clearWatch(state.nav.watchId);
        state.nav.watchId = null;
    }
    if (state.layers.gps) {
        state.layers.gps.clearLayers();
    }
    state.nav.gpsMarker = null;
    state.nav.gpsTrail = null;
    state.nav.trailPoints = [];
    state.nav.lastGeoPos = null;
    state.nav.lastMapPos = null;
    document.getElementById('liveNavHud')?.classList.add('hidden');
    document.getElementById('stopNavBtn')?.classList.add('hidden');
}

async function submitRouteFeedback() {
    if (!state.lastEvaluationLogId) {
        showToast(state.lastRouteSteps.length
            ? 'Route feedback can only be saved while connected.'
            : 'Compute a route before submitting feedback.');
        return;
    }
    try {
        const res = await apiFetch('/api/routes/feedback', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                evaluationLogId: state.lastEvaluationLogId,
                rating: Number(document.getElementById('routeRatingSelect').value),
                comment: document.getElementById('routeFeedbackComment').value
            })
        });
        showToast(res.message);
        document.getElementById('routeFeedbackComment').value = '';
    } catch (err) {
        showToast(err.message);
    }
}

async function loadVisionStatus() {
    try {
        const data = await apiFetch('/api/vision/status');
        document.getElementById('visionEngineBadge').textContent = data.engineStatus;
    } catch { /* ignore */ }
}

function fillCurrentGps() {
    if (!navigator.geolocation) {
        showToast('Geolocation not supported in this browser.');
        return;
    }
    navigator.geolocation.getCurrentPosition(pos => {
        document.getElementById('visionLat').value = pos.coords.latitude.toFixed(6);
        document.getElementById('visionLng').value = pos.coords.longitude.toFixed(6);
    }, err => showToast('GPS error: ' + err.message));
}

async function analyzePathwayImage(e) {
    e.preventDefault();
    const fileInput = document.getElementById('visionImageInput');
    if (!fileInput.files.length) return;

    const formData = new FormData();
    formData.append('image', fileInput.files[0]);
    const segId = document.getElementById('visionSegmentSelect').value;
    if (segId) formData.append('segmentId', segId);
    const lat = document.getElementById('visionLat').value;
    const lng = document.getElementById('visionLng').value;
    if (lat) formData.append('latitude', lat);
    if (lng) formData.append('longitude', lng);
    formData.append('applyToSegment', document.getElementById('applyToSegmentCheck').checked);

    try {
        const res = await apiFetch('/api/vision/analyze', { method: 'POST', body: formData });
        renderVisionResult(res);
        loadRecentObservations();
        if (res.segmentUpdated) {
            loadCampusGraph();
        }
        showToast('Image analyzed successfully!');
    } catch (err) {
        showToast(err.message);
    }
}

function renderVisionResult(res) {
    document.getElementById('visionResultBox').classList.remove('hidden');
    const badge = document.getElementById('visionPrimaryBadge');
    badge.textContent = res.primaryFeature;
    badge.className = 'badge ' + (res.lowConfidenceFlag ? 'badge-CAUTION' : 'badge-VERIFIED');

    document.getElementById('visionConfidenceText').textContent =
        `Confidence: ${Math.round(res.confidenceScore * 100)}%`;
    document.getElementById('visionTimeText').textContent =
        `${res.modelEngine} · ${res.inferenceMs} ms`;
    document.getElementById('visionPreviewImg').src = res.imageUrl;
    document.getElementById('visionSummaryText').textContent = res.summaryText;
    document.getElementById('visionUncertaintyNotice').textContent = res.uncertaintyNotice;

    const lowBox = document.getElementById('visionLowConfNotice');
    if (res.lowConfidenceFlag) {
        lowBox.classList.remove('hidden');
        lowBox.textContent = 'Low confidence prediction: NOT treated as confirmed fact on the route graph.';
    } else {
        lowBox.classList.add('hidden');
    }

    document.getElementById('visionDetectionsList').innerHTML = (res.detections || []).map(d => `
        <li>
            <strong>${d.feature}</strong> — ${Math.round(d.confidence * 100)}%
            <span class="badge ${d.confirmed ? 'badge-VERIFIED' : 'badge-CAUTION'}">${d.confirmed ? 'Confirmed' : 'Low Conf.'}</span>
            <div class="muted">${escapeHtml(d.boundingBoxNote || '')}</div>
        </li>
    `).join('');
}

async function loadRecentObservations() {
    try {
        const list = await apiFetch('/api/vision/observations');
        document.getElementById('recentObservationsList').innerHTML = list.length
            ? list.map(o => `
                <div class="item-card">
                    <div style="display:flex;justify-content:space-between;">
                        <strong>${o.primaryFeature} (${Math.round(o.confidenceScore * 100)}%)</strong>
                        <span class="badge ${o.lowConfidenceFlag ? 'badge-CAUTION' : 'badge-VERIFIED'}">${o.modelEngine}</span>
                    </div>
                    <div class="muted">${escapeHtml(o.segmentName || 'Standalone')} · ${escapeHtml(o.imageFilename)}</div>
                    <p style="margin:4px 0 0;">${escapeHtml(o.summaryText || '')}</p>
                </div>
            `).join('')
            : '<p class="muted">No vision observations recorded yet.</p>';
    } catch { /* ignore */ }
}

async function submitReport(e) {
    e.preventDefault();
    try {
        await apiFetch('/api/reports', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                segmentId: Number(document.getElementById('reportSegmentSelect').value),
                featureType: document.getElementById('reportFeatureSelect').value,
                severity: document.getElementById('reportSeveritySelect').value,
                reporterName: document.getElementById('reporterNameInput').value,
                description: document.getElementById('reportDescInput').value
            })
        });
        document.getElementById('reportDescInput').value = '';
        showToast('Pathway report submitted!');
        loadReports();
    } catch (err) {
        showToast(err.message);
    }
}

async function loadReports() {
    try {
        const reports = await apiFetch('/api/reports');
        document.getElementById('reportsList').innerHTML = reports.length
            ? reports.map(r => `
                <div class="item-card">
                    <div style="display:flex;justify-content:space-between;align-items:center;">
                        <strong>${escapeHtml(r.segmentName)}</strong>
                        <span class="badge badge-${r.status}">${r.status}</span>
                    </div>
                    <div class="muted">${r.featureType} · Severity: ${r.severity} · By ${escapeHtml(r.reporterName)}</div>
                    <p style="margin:4px 0;">${escapeHtml(r.description)}</p>
                    ${r.status === 'PENDING' ? `
                        <div style="display:flex;gap:6px;">
                            <button class="btn btn-sm btn-primary" onclick="updateReportStatus(${r.id}, 'VERIFIED')">Verify &amp; Apply</button>
                            <button class="btn btn-sm btn-outline" onclick="updateReportStatus(${r.id}, 'RESOLVED')">Mark Resolved</button>
                            <button class="btn btn-sm btn-danger" onclick="updateReportStatus(${r.id}, 'REJECTED')">Reject</button>
                        </div>
                    ` : ''}
                </div>
            `).join('')
            : '<p class="muted">No reports submitted yet.</p>';
    } catch { /* ignore */ }
}

window.updateReportStatus = async (reportId, status) => {
    try {
        await apiFetch(`/api/reports/${reportId}/status`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ status, applyToSegment: true })
        });
        showToast(`Report marked ${status}`);
        loadReports();
        loadCampusGraph();
    } catch (err) {
        showToast(err.message);
    }
};

async function importOsmCampus(e) {
    e.preventDefault();
    try {
        const res = await apiFetch('/api/campus/import-osm', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                collegeQuery: document.getElementById('osmCollegeQuery').value,
                latitude: document.getElementById('osmLat').value ? Number(document.getElementById('osmLat').value) : null,
                longitude: document.getElementById('osmLng').value ? Number(document.getElementById('osmLng').value) : null,
                radiusMeters: Number(document.getElementById('osmRadius').value || 350),
                replaceExisting: document.getElementById('osmReplaceCheck').checked
            })
        });
        showToast(`Imported ${res.importedNodes} nodes and ${res.importedSegments} paths!`);
        loadCampusGraph();
    } catch (err) {
        showToast(err.message);
    }
}

async function addCampusNode(e) {
    e.preventDefault();
    try {
        await apiFetch('/api/campus/nodes', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                name: document.getElementById('nodeNameInput').value,
                category: document.getElementById('nodeCatSelect').value,
                latitude: Number(document.getElementById('nodeLatInput').value),
                longitude: Number(document.getElementById('nodeLngInput').value),
                campusName: state.graph.campusName
            })
        });
        document.getElementById('nodeNameInput').value = '';
        showToast('Campus node added!');
        loadCampusGraph();
    } catch (err) {
        showToast(err.message);
    }
}

async function addPathSegment(e) {
    e.preventDefault();
    try {
        await apiFetch('/api/campus/segments', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                name: document.getElementById('segNameInput').value,
                startNodeId: Number(document.getElementById('segStartSelect').value),
                endNodeId: Number(document.getElementById('segEndSelect').value),
                distanceMeters: Number(document.getElementById('segDistInput').value || 0),
                surfaceQuality: document.getElementById('segSurfaceSelect').value,
                hasStairs: document.getElementById('segStairsCheck').checked,
                hasRamp: document.getElementById('segRampCheck').checked,
                verificationStatus: document.getElementById('segVerifiedCheck').checked ? 'VERIFIED' : 'UNKNOWN',
                confidenceScore: document.getElementById('segVerifiedCheck').checked ? 0.9 : 0.0
            })
        });
        document.getElementById('segNameInput').value = '';
        showToast('Path segment added!');
        loadCampusGraph();
    } catch (err) {
        showToast(err.message);
    }
}

async function loadEvaluationDashboard() {
    try {
        const d = await apiFetch('/api/evaluation/dashboard');
        document.getElementById('evalStatsGrid').innerHTML = `
            <div class="stat-card"><span>Campus Nodes</span><strong>${d.totalNodes}</strong></div>
            <div class="stat-card"><span>Total Segments</span><strong>${d.totalSegments}</strong></div>
            <div class="stat-card"><span>Verified / Partial / Unknown</span><strong>${d.verifiedSegments} / ${d.partialSegments} / ${d.unknownSegments}</strong></div>
            <div class="stat-card"><span>Vision Observations</span><strong>${d.totalObservations}</strong><small class="muted">${d.lowConfidenceObservations} low confidence</small></div>
            <div class="stat-card"><span>Pathway Reports</span><strong>${d.totalReports}</strong><small class="muted">${d.pendingReports} pending review</small></div>
            <div class="stat-card"><span>Routes Evaluated</span><strong>${d.totalRoutesEvaluated}</strong><small class="muted">Avg Rating: ${d.averageUserRating ?? 'N/A'}</small></div>
            <div class="stat-card"><span>Avg Segment Confidence</span><strong>${Math.round(d.averageConfidenceScore * 100)}%</strong></div>
        `;

        const distEntries = Object.entries(d.featureDistribution || {});
        document.getElementById('featureDistBox').innerHTML = distEntries.length
            ? distEntries.map(([k, v]) => `<div class="item-card"><strong>${k}</strong>: ${v} observations</div>`).join('')
            : '<p class="muted">Upload pathway images in Vision Scanner to see feature distribution.</p>';

        document.getElementById('recentEvalTableBox').innerHTML = (d.recentEvaluations || []).length
            ? `<table>
                <thead><tr><th>Algo</th><th>Profile</th><th>Dist (m)</th><th>Cost</th><th>Unknown</th><th>Rating</th></tr></thead>
                <tbody>
                    ${d.recentEvaluations.map(r => `
                        <tr>
                            <td>${r.algorithm}</td>
                            <td>${r.profileType}</td>
                            <td>${r.totalDistanceMeters}</td>
                            <td>${r.totalCost}</td>
                            <td>${r.unknownSegmentsCount}</td>
                            <td>${r.userRating ? r.userRating + ' ★' : '-'}</td>
                        </tr>
                    `).join('')}
                </tbody>
               </table>`
            : '<p class="muted">Run route recommendations to populate evaluation logs.</p>';
    } catch { /* ignore */ }
}

function showToast(msg) {
    const t = document.getElementById('toast');
    t.textContent = msg;
    t.classList.remove('hidden');
    clearTimeout(window._toastTimer);
    window._toastTimer = setTimeout(() => t.classList.add('hidden'), 3600);
}

function escapeHtml(str) {
    return String(str ?? '')
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;');
}
