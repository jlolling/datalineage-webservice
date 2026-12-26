package de.jlo.datalineage.web;

import java.util.List;

/**
 * Look of the nodes of one type.
 *
 * @param match keywords; a node gets this look if its type contains one of them (case ignored).
 *              Not used for the default.
 * @param shape name of the shape: a Cytoscape.js shape (rectangle, ellipse, hexagon ...) or one of the own shapes
 *              process, document, report (see app.js)
 * @param color #rrggbb, used for the border, the fill is a light tint of it
 */
public record NodeType(List<String> match, String shape, String color) {
}
