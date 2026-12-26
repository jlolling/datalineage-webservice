"use strict";

// Look of the node types. The type from the database is matched by keyword, case ignored.
const NODE_STYLES = [
	{ key: "job", label: "Talend Job", shape: "round-rectangle", color: "#2f6fdf" },
	{ key: "view", label: "View", shape: "barrel", color: "#8a5cf6" },
	{ key: "table", label: "Tabelle", shape: "barrel", color: "#1f9d6b" },
	{ key: "python", label: "Python Script", shape: "hexagon", color: "#d99a00" },
	{ key: "script", label: "Script", shape: "hexagon", color: "#d99a00" },
	{ key: "", label: "Sonstige", shape: "ellipse", color: "#8a94a6" }
];
const EDGE_COLORS = { read: "#5b8def", write: "#2e9e5b", create: "#e07b39" };
const EDGE_DEFAULT_COLOR = "#8a94a6";
const MIN_START_ZOOM = 1.0;

const state = { nodes: [], selected: null, cy: null };
const $ = id => document.getElementById(id);

function nodeStyle(type) {
	const t = (type || "").toLowerCase();
	return NODE_STYLES.find(s => t.includes(s.key));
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

async function loadNodes() {
	try {
		state.nodes = await fetchJson("api/nodes");
	} catch (e) {
		showMessage("Die Knoten konnten nicht geladen werden: " + e.message, true);
		return;
	}
	const types = [...new Set(state.nodes.map(n => n.type))].sort();
	const select = $("typeFilter");
	for (const type of types) {
		select.add(new Option(type, type));
	}
	renderNodeList();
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
	$("nodeCount").textContent = `${matches.length} von ${state.nodes.length} Knoten`;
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
		showMessage("Der Graph konnte nicht geladen werden: " + e.message, true);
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
		elements.push({ data: { ...n, label, shape: style.shape, color: style.color,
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
				"shape": "data(shape)", "background-color": "data(fill)",
				"border-color": "data(color)", "border-width": 2,
				"label": "data(label)", "text-valign": "center", "text-halign": "center",
				"text-wrap": "wrap", "text-max-width": 170, "font-size": 13, "font-weight": 600, "color": "#0b0f19",
				"width": 190, "height": 52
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
	const meta = [root.location, root.type, `${graph.nodes.length} Knoten`, `${graph.edges.length} Kanten`].filter(Boolean).join(" · ");
	const warning = graph.truncated ? `<span class="warning">gekürzt (Tiefe oder Knotenlimit erreicht)</span>` : "";
	$("title").innerHTML = `${escapeHtml(root.name)}<span class="meta">${escapeHtml(meta)}</span>${warning}`;
	if (graph.edges.length === 0) {
		showMessage("Keine Kanten zu diesem Knoten in der gewählten Richtung.");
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
	if (items.length === 0) return "<p class=\"hint\">keine</p>";
	return "<ul>" + items.map(n => `<li>${escapeHtml(n)}</li>`).join("") + "</ul>";
}

function row(label, value) {
	return value ? `<dt>${label}</dt><dd>${escapeHtml(value)}</dd>` : "";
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
			${row("Ort", d.location)}
			${row("Typ", d.type)}
			${row("Verantwortlich", d.responsible)}
			${row("ID", d.id)}
		</dl>
		${d.description ? `<p class="description">${escapeHtml(d.description)}</p>` : ""}
		<strong>Eingänge</strong>${listOf(incoming)}
		<strong>Ausgänge</strong>${listOf(outgoing)}
		${isRoot ? "" : `<button type="button" id="recenter">Lineage dieses Knotens zeigen</button>`}`);
	if (!isRoot) $("recenter").onclick = () => selectNode(node.id());
}

function showEdgeDetails(edge) {
	fadeExcept(edge.union(edge.connectedNodes()));
	showDetails(`
		<h2>${escapeHtml(edge.data("type"))}</h2>
		<dl>
			<dt>Von</dt><dd>${escapeHtml(displayName(edge.source()))}</dd>
			<dt>Nach</dt><dd>${escapeHtml(displayName(edge.target()))}</dd>
			<dt>Name</dt><dd>${escapeHtml(edge.data("name") || "–")}</dd>
		</dl>`);
}

function showDetails(html) {
	const panel = $("details");
	panel.innerHTML = `<button type="button" class="close" title="Schließen">×</button>` + html;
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
	$("fitButton").addEventListener("click", () => state.cy && state.cy.fit(undefined, 30));
	$("pngButton").addEventListener("click", () => {
		if (!state.cy) return;
		const a = document.createElement("a");
		a.href = state.cy.png({ full: true, scale: 2, bg: "#ffffff" });
		a.download = `lineage-${state.selected.replace(/[^\w.-]+/g, "_")}.png`;
		a.click();
	});
	window.addEventListener("hashchange", applyHash);
	loadNodes().then(applyHash);
}

init();
