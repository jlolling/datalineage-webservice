"use strict";

// Look of the node types: loaded from /api/node-types (node-types.json), this is only used if that fails.
const FALLBACK_NODE_TYPES = { types: [], default: { shape: "ellipse", color: "#8a94a6" } };

// Shapes Cytoscape.js draws itself
const CYTOSCAPE_SHAPES = new Set(["ellipse", "triangle", "round-triangle", "rectangle", "round-rectangle",
	"bottom-round-rectangle", "cut-rectangle", "barrel", "rhomboid", "right-rhomboid", "diamond", "round-diamond",
	"pentagon", "round-pentagon", "hexagon", "round-hexagon", "concave-hexagon", "heptagon", "round-heptagon",
	"octagon", "round-octagon", "star", "tag", "round-tag", "vee"]);

// Own shapes as polygons, points from -1 to 1 relative to the node size (y grows downwards)
function waveBottom(steps, amplitude) {
	const points = [];
	for (let i = 0; i <= steps; i++) {
		const x = 1 - 2 * i / steps; // from right to left
		points.push(x, 0.72 + amplitude * Math.sin(Math.PI * (1 - x)));
	}
	return points;
}
// cylinder (database drum): lid and bottom are half ellipses, CYLINDER_CAP = their height as part of half the node height
const CYLINDER_CAP = 0.3;
function cylinderOutline(steps) {
	const top = 1 - CYLINDER_CAP, points = [];
	for (let i = 0; i <= steps; i++) { // lid, upper half, left to right
		const t = Math.PI * i / steps;
		points.push(-Math.cos(t), -top - CYLINDER_CAP * Math.sin(t));
	}
	for (let i = 0; i <= steps; i++) { // bottom, lower half, right to left
		const t = Math.PI * i / steps;
		points.push(Math.cos(t), top + CYLINDER_CAP * Math.sin(t));
	}
	return points;
}
const NODE_WIDTH = 190, NODE_HEIGHT = 52, CYLINDER_HEIGHT = 62;
// front edge of the lid, a polygon cannot draw it: SVG as background image, one per color
function cylinderLid(color) {
	const w = NODE_WIDTH, h = CYLINDER_HEIGHT, ry = CYLINDER_CAP * h / 2, y = ry;
	const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">`
		+ `<path d="M0,${y} A${w / 2},${ry} 0 0 0 ${w},${y}" fill="none" stroke="${color}" stroke-width="2"/></svg>`;
	return "data:image/svg+xml;utf8," + encodeURIComponent(svg);
}

const CUSTOM_SHAPES = {
	// database drum, used for tables and views
	cylinder: cylinderOutline(24),
	// process arrow: notch on the left, point on the right
	process: [-1, -1, 0.78, -1, 1, 0, 0.78, 1, -1, 1, -0.84, 0],
	// sheet with a folded corner at the top right
	document: [-1, -1, 0.8, -1, 1, -0.55, 1, 1, -1, 1],
	// flowchart symbol for a report: sheet with a wavy bottom edge
	report: [-1, -1, 1, -1, ...waveBottom(16, 0.2)]
};

const EDGE_COLORS = { read: "#5b8def", write: "#2e9e5b", create: "#e07b39" };
const EDGE_DEFAULT_COLOR = "#8a94a6";
const MIN_START_ZOOM = 1.0;

const state = { nodes: [], selected: null, cy: null, nodeTypes: FALLBACK_NODE_TYPES, messages: {} };
const $ = id => document.getElementById(id);

// ---------- texts in the language of the browser (messages_<lang>.properties via /api/messages) ----------

// t("key", arg0, arg1 ...): text with {0}, {1} ... replaced; the key itself if the text is missing
function t(key, ...args) {
	const text = state.messages[key] ?? key;
	return text.replace(/\{(\d+)\}/g, (m, i) => args[i] ?? m);
}

// number with the singular text (key.one) for 1
function tCount(key, n) {
	return t(n === 1 && state.messages[key + ".one"] ? key + ".one" : key, n);
}

async function loadMessages() {
	try {
		state.messages = await fetchJson("api/messages");
	} catch (e) {
		console.warn("Texts could not be loaded: " + e.message);
	}
	document.documentElement.lang = state.messages["app.language"] || "en";
	document.querySelectorAll("[data-i18n]").forEach(el => { el.textContent = t(el.dataset.i18n); });
	document.querySelectorAll("[data-i18n-placeholder]").forEach(el => { el.placeholder = t(el.dataset.i18nPlaceholder); });
	document.querySelectorAll("[data-i18n-title]").forEach(el => { el.title = t(el.dataset.i18nTitle); });
}

// first entry with a keyword contained in the type wins (case ignored), otherwise the default
function nodeStyle(type) {
	const t = (type || "").toLowerCase();
	const found = state.nodeTypes.types.find(nt => nt.match.some(m => t.includes(m.toLowerCase())));
	return found || state.nodeTypes.default;
}

function isKnownShape(shape) {
	return CYTOSCAPE_SHAPES.has(shape) || shape in CUSTOM_SHAPES;
}

async function loadNodeTypes() {
	try {
		const config = await fetchJson("api/node-types");
		for (const nt of [...config.types, config.default]) {
			if (!isKnownShape(nt.shape)) {
				console.warn(`node-types.json: unknown shape "${nt.shape}", using ellipse`);
				nt.shape = "ellipse";
			}
		}
		state.nodeTypes = config;
	} catch (e) {
		console.warn("Node types could not be loaded, using the fallback: " + e.message);
	}
}

function nodeShapeStyles() {
	const styles = [{ selector: "node", style: { "shape": "data(shape)" } }];
	for (const [name, points] of Object.entries(CUSTOM_SHAPES)) {
		styles.push({ selector: `node[shapeName = "${name}"]`, style: { "shape-polygon-points": points.join(" ") } });
	}
	return styles;
}

// opaque mix of a color with white (share = part of the color), keeps the text readable on the fill
function tint(hex, share) {
	const c = parseInt(hex.slice(1), 16);
	const mix = v => Math.round(255 - (255 - v) * share);
	const rgb = [mix(c >> 16 & 255), mix(c >> 8 & 255), mix(c & 255)];
	return "#" + rgb.map(v => v.toString(16).padStart(2, "0")).join("");
}

function edgeColor(type) {
	return EDGE_COLORS[(type || "").toLowerCase()] || EDGE_DEFAULT_COLOR;
}

function escapeHtml(s) {
	return String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}

async function fetchJson(url) {
	const response = await fetch(url);
	if (!response.ok) {
		throw new Error(`${response.status} ${response.statusText}`);
	}
	return response.json();
}

// ---------- selection list ----------

// returns false if the nodes could not be loaded (the previous list stays)
async function loadNodes() {
	try {
		state.nodes = await fetchJson("api/nodes");
	} catch (e) {
		showMessage(t("error.loadNodes", e.message), true);
		return false;
	}
	const types = [...new Set(state.nodes.map(n => n.type))].sort();
	const select = $("typeFilter");
	const current = select.value;
	while (select.options.length > 1) {
		select.remove(1); // keep the first entry "all types"
	}
	for (const type of types) {
		select.add(new Option(type, type));
	}
	select.value = types.includes(current) ? current : "";
	renderNodeList();
	return true;
}

// reads the tables nodes and edges again: node list, type filter and the graph of the selected node
async function refresh() {
	const button = $("refreshButton");
	button.disabled = true;
	try {
		await loadNodeTypes();
		if (!await loadNodes()) return;
		if (state.selected) {
			await loadLineage();
		} else {
			hideMessage();
		}
	} finally {
		button.disabled = false;
	}
}

function renderNodeList() {
	const search = $("search").value.trim().toLowerCase();
	const type = $("typeFilter").value;
	const list = $("nodeList");
	const matches = state.nodes.filter(n =>
		(!type || n.type === type) && (!search || n.name.toLowerCase().includes(search)
			|| (n.location || "").toLowerCase().includes(search)));
	list.replaceChildren(...matches.map(n => {
		const li = document.createElement("li");
		li.dataset.id = n.id;
		li.title = n.id;
		li.innerHTML = `<span class="text"><span class="name">${escapeHtml(n.name)}</span>`
			+ `<span class="location">${escapeHtml(n.location || "")}</span></span>`
			+ `<span class="type">${escapeHtml(n.type)}</span>`;
		if (n.id === state.selected) {
			li.classList.add("selected");
		}
		return li;
	}));
	$("nodeCount").textContent = t("nodes.count", matches.length, state.nodes.length);
}

// ---------- URL state: #node=...&direction=...&depth=... ----------

function readHash() {
	const p = new URLSearchParams(location.hash.slice(1));
	return { node: p.get("node"), direction: p.get("direction") || "BOTH", depth: parseInt(p.get("depth") || "0", 10) || 0 };
}

function writeHash(node) {
	const p = new URLSearchParams({ node, direction: currentDirection(), depth: String(currentDepth()) });
	const hash = "#" + p.toString();
	if (location.hash !== hash) {
		location.hash = hash; // triggers hashchange -> loadLineage
	} else {
		loadLineage();
	}
}

function applyHash() {
	const h = readHash();
	const radio = document.querySelector(`input[name=direction][value="${h.direction}"]`);
	if (radio) radio.checked = true;
	$("depth").value = h.depth;
	if (h.node) {
		state.selected = h.node;
		renderNodeList();
		loadLineage();
	}
}

function currentDirection() {
	return document.querySelector("input[name=direction]:checked").value;
}

function currentDepth() {
	return Math.max(0, parseInt($("depth").value, 10) || 0);
}

// ---------- graph ----------

async function loadLineage() {
	const node = state.selected;
	if (!node) return;
	const url = `api/lineage?node=${encodeURIComponent(node)}&direction=${currentDirection()}&depth=${currentDepth()}`;
	let graph;
	try {
		graph = await fetchJson(url);
	} catch (e) {
		showMessage(t("error.loadGraph", e.message), true);
		return;
	}
	if (node !== state.selected) return; // a newer selection is already loading
	drawGraph(graph);
}

function drawGraph(graph) {
	hideDetails();
	const elements = [];
	for (const n of graph.nodes) {
		const style = nodeStyle(n.type);
		const label = n.location ? `${n.name}\n${n.location}` : n.name;
		const shape = style.shape in CUSTOM_SHAPES ? "polygon" : style.shape;
		const lid = style.shape === "cylinder" ? cylinderLid(style.color) : undefined;
		elements.push({ data: { ...n, label, shape, shapeName: style.shape, lid, color: style.color,
			fill: tint(style.color, n.id === graph.root ? 0.3 : 0.12), root: n.id === graph.root } });
	}
	graph.edges.forEach((e, i) => {
		elements.push({ data: { id: "e" + i, source: e.inputNode, target: e.outputNode, type: e.type, name: e.name, color: edgeColor(e.type) } });
	});

	if (state.cy) state.cy.destroy();
	state.cy = cytoscape({
		container: $("graph"),
		elements,
		wheelSensitivity: 0.3,
		style: [
			{ selector: "node", style: {
				"background-color": "data(fill)",
				"border-color": "data(color)", "border-width": 2,
				"label": "data(label)", "text-valign": "center", "text-halign": "center",
				"text-wrap": "wrap", "text-max-width": 170, "font-size": 13, "font-weight": 600, "color": "#0b0f19",
				"width": NODE_WIDTH, "height": NODE_HEIGHT
			} },
			...nodeShapeStyles(),
			{ selector: 'node[shapeName = "cylinder"]', style: { "height": CYLINDER_HEIGHT, "text-margin-y": 4 } },
			{ selector: "node[lid]", style: {
				"background-image": "data(lid)", "background-width": "100%", "background-height": "100%",
				"background-clip": "none", "background-image-containment": "over", "bounds-expansion": 2
			} },
			{ selector: "node[?root]", style: { "border-width": 4, "font-weight": "bold" } },
			{ selector: "node:selected", style: { "border-color": "#1d2330" } },
			{ selector: "edge", style: {
				"width": 2, "line-color": "data(color)", "target-arrow-color": "data(color)",
				"target-arrow-shape": "triangle", "curve-style": "bezier",
				"label": "data(type)", "font-size": 10, "color": "#667085",
				"text-background-color": "#ffffff", "text-background-opacity": 1, "text-background-padding": 2
			} },
			{ selector: "edge:selected", style: { "width": 4 } },
			{ selector: ".faded", style: { "opacity": 0.2 } }
		],
		// nodeSep is the vertical distance in LR, edgeSep keeps parallel edges and nodes apart
		layout: { name: "dagre", rankDir: "LR", nodeSep: 70, rankSep: 140, edgeSep: 40 }
	});
	// large graphs: stay readable and start at the selected node, "Einpassen" shows everything
	if (state.cy.zoom() < MIN_START_ZOOM) {
		state.cy.zoom(MIN_START_ZOOM);
		state.cy.center(state.cy.getElementById(graph.root));
	}

	state.cy.on("tap", "node", evt => showNodeDetails(evt.target));
	state.cy.on("tap", "edge", evt => showEdgeDetails(evt.target));
	state.cy.on("dbltap", "node", evt => selectNode(evt.target.id()));
	state.cy.on("tap", evt => { if (evt.target === state.cy) { hideDetails(); unfade(); } });

	const root = graph.nodes.find(n => n.id === graph.root);
	const meta = [root.location, root.type, tCount("graph.nodes", graph.nodes.length), tCount("graph.edges", graph.edges.length)].filter(Boolean).join(" · ");
	const warning = graph.truncated ? `<span class="warning">${escapeHtml(t("graph.truncated"))}</span>` : "";
	$("title").innerHTML = `${escapeHtml(root.name)}<span class="meta">${escapeHtml(meta)}</span>${warning}`;
	if (graph.edges.length === 0) {
		showMessage(t("graph.noEdges"));
	} else {
		hideMessage();
	}
	renderLegend(graph);
}

function renderLegend(graph) {
	const nodeTypes = new Map();
	for (const n of graph.nodes) {
		const s = nodeStyle(n.type);
		nodeTypes.set(n.type, s.color);
	}
	const edgeTypes = new Set(graph.edges.map(e => e.type));
	const parts = [];
	for (const [type, color] of nodeTypes) {
		parts.push(`<span><i style="background:${color}"></i>${escapeHtml(type)}</span>`);
	}
	for (const type of edgeTypes) {
		parts.push(`<span><i class="line" style="background:${edgeColor(type)}"></i>${escapeHtml(type)}</span>`);
	}
	$("legend").innerHTML = parts.join("");
}

function fadeExcept(collection) {
	state.cy.elements().addClass("faded");
	collection.removeClass("faded");
}

function unfade() {
	if (state.cy) state.cy.elements().removeClass("faded");
}

function displayName(node) {
	const loc = node.data("location");
	return loc ? `${node.data("name")} (${loc})` : node.data("name");
}

function listOf(items) {
	if (items.length === 0) return `<p class="hint">${escapeHtml(t("details.none"))}</p>`;
	return "<ul>" + items.map(n => `<li>${escapeHtml(n)}</li>`).join("") + "</ul>";
}

function row(label, value) {
	return value ? `<dt>${escapeHtml(label)}</dt><dd>${escapeHtml(value)}</dd>` : "";
}

function showNodeDetails(node) {
	const incoming = node.incomers("edge").map(e => `${displayName(e.source())}: ${e.data("type")}`);
	const outgoing = node.outgoers("edge").map(e => `${displayName(e.target())}: ${e.data("type")}`);
	const d = node.data();
	fadeExcept(node.closedNeighborhood());
	const isRoot = node.data("root");
	showDetails(`
		<h2>${escapeHtml(d.name)}</h2>
		<dl>
			${row(t("details.location"), d.location)}
			${row(t("details.type"), d.type)}
			${row(t("details.responsible"), d.responsible)}
			${row(t("details.id"), d.id)}
		</dl>
		${d.description ? `<p class="description">${escapeHtml(d.description)}</p>` : ""}
		<strong>${escapeHtml(t("details.inputs"))}</strong>${listOf(incoming)}
		<strong>${escapeHtml(t("details.outputs"))}</strong>${listOf(outgoing)}
		${isRoot ? "" : `<button type="button" id="recenter">${escapeHtml(t("details.showLineage"))}</button>`}`);
	if (!isRoot) $("recenter").onclick = () => selectNode(node.id());
}

function showEdgeDetails(edge) {
	fadeExcept(edge.union(edge.connectedNodes()));
	showDetails(`
		<h2>${escapeHtml(edge.data("type"))}</h2>
		<dl>
			<dt>${escapeHtml(t("edge.from"))}</dt><dd>${escapeHtml(displayName(edge.source()))}</dd>
			<dt>${escapeHtml(t("edge.to"))}</dt><dd>${escapeHtml(displayName(edge.target()))}</dd>
			<dt>${escapeHtml(t("edge.name"))}</dt><dd>${escapeHtml(edge.data("name") || "–")}</dd>
		</dl>`);
}

function showDetails(html) {
	const panel = $("details");
	panel.innerHTML = `<button type="button" class="close" title="${escapeHtml(t("details.close"))}">×</button>` + html;
	panel.querySelector(".close").onclick = () => { hideDetails(); unfade(); };
	panel.hidden = false;
}

function hideDetails() {
	$("details").hidden = true;
}

function showMessage(text, isError) {
	const m = $("message");
	m.textContent = text;
	m.classList.toggle("error", !!isError);
	m.hidden = false;
}

function hideMessage() {
	$("message").hidden = true;
}

function selectNode(id) {
	state.selected = id;
	renderNodeList();
	writeHash(id);
}

// ---------- wiring ----------

function init() {
	$("search").addEventListener("input", renderNodeList);
	$("typeFilter").addEventListener("change", renderNodeList);
	$("nodeList").addEventListener("click", evt => {
		const li = evt.target.closest("li");
		if (li) selectNode(li.dataset.id);
	});
	document.querySelectorAll("input[name=direction]").forEach(r => r.addEventListener("change", () => state.selected && writeHash(state.selected)));
	$("depth").addEventListener("change", () => state.selected && writeHash(state.selected));
	$("refreshButton").addEventListener("click", refresh);
	$("fitButton").addEventListener("click", () => state.cy && state.cy.fit(undefined, 30));
	$("pngButton").addEventListener("click", () => {
		if (!state.cy) return;
		const a = document.createElement("a");
		a.href = state.cy.png({ full: true, scale: 2, bg: "#ffffff" });
		a.download = `lineage-${state.selected.replace(/[^\w.-]+/g, "_")}.png`;
		a.click();
	});
	window.addEventListener("hashchange", applyHash);
	Promise.all([loadMessages(), loadNodeTypes()]).then(loadNodes).then(applyHash);
}

init();
