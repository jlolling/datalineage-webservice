package de.jlo.datalineage.web;

import java.util.List;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Content of node-types.json: the types are checked in their order, the first match wins,
 * nodes that match none get the default.
 */
public record NodeTypeConfig(List<NodeType> types, @JsonProperty("default") NodeType defaultType) {

	private static final Pattern SHAPE = Pattern.compile("[a-z][a-z-]*");
	private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

	/**
	 * @throws IllegalArgumentException with a message that names the wrong entry
	 */
	public void validate() {
		if (types == null) {
			throw new IllegalArgumentException("\"types\" is missing");
		}
		for (int i = 0; i < types.size(); i++) {
			NodeType type = types.get(i);
			String where = "types[" + i + "]";
			if (type == null || type.match() == null || type.match().isEmpty()
					|| type.match().stream().anyMatch(m -> m == null || m.isBlank())) {
				throw new IllegalArgumentException(where + ": \"match\" needs at least one keyword");
			}
			checkLook(where, type);
		}
		if (defaultType == null) {
			throw new IllegalArgumentException("\"default\" is missing");
		}
		checkLook("default", defaultType);
	}

	private static void checkLook(String where, NodeType type) {
		if (type.shape() == null || SHAPE.matcher(type.shape()).matches() == false) {
			throw new IllegalArgumentException(where + ": \"shape\" must be a shape name, found: " + type.shape());
		}
		if (type.color() == null || COLOR.matcher(type.color()).matches() == false) {
			throw new IllegalArgumentException(where + ": \"color\" must be #rrggbb, found: " + type.color());
		}
	}

}
