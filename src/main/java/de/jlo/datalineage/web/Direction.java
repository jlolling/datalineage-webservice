package de.jlo.datalineage.web;

public enum Direction {
	/** everything that flows into the node */
	UPSTREAM,
	/** everything that flows out of the node */
	DOWNSTREAM,
	BOTH;
}
