package de.jlo.datalineage.web;

/**
 * A directed edge: data flows from inputNode to outputNode (both are node ids).
 * Type is e.g. read, write or create.
 */
public record LineageEdge(String inputNode, String outputNode, String type, String name) {
}
