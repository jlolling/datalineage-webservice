package de.jlo.datalineage.web;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Reads the tables nodes and edges.
 */
@Repository
public class LineageRepository {

	/** keeps IN lists below the limits of the databases */
	static final int IN_LIST_CHUNK = 500;

	private static final RowMapper<LineageNode> NODE_MAPPER = (rs, i) -> new LineageNode(
			rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6));
	private static final RowMapper<LineageEdge> EDGE_MAPPER = (rs, i) -> new LineageEdge(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));

	private final JdbcTemplate jdbc;
	private final String nodesTable;
	private final String nodesSelect;
	private final String edgesSelect;

	public LineageRepository(JdbcTemplate jdbc, LineageProperties properties) {
		this.jdbc = jdbc;
		this.nodesTable = properties.qualifiedNodesTable();
		this.nodesSelect = "select id, name, location, type, responsible, description from " + nodesTable;
		this.edgesSelect = "select input_node, output_node, type, name from " + properties.qualifiedEdgesTable();
	}

	public int countNodes() {
		Integer count = jdbc.queryForObject("select count(*) from " + nodesTable, Integer.class);
		return count == null ? 0 : count;
	}

	public List<LineageNode> findAllNodes() {
		return jdbc.query(nodesSelect + " order by name, location", NODE_MAPPER);
	}

	/**
	 * Nodes whose id, name or description contains the text (case ignored).
	 * @param text     searched text, empty means all nodes
	 * @param type     exact type (case ignored) or null
	 * @param location exact location (case ignored) or null
	 * @param limit    maximum number of nodes
	 */
	public List<LineageNode> searchNodes(String text, String type, String location, int limit) {
		StringBuilder sql = new StringBuilder(nodesSelect).append(" where 1 = 1");
		List<Object> args = new ArrayList<>();
		if (text != null && text.isBlank() == false) {
			String pattern = "%" + escapeLike(text.trim().toLowerCase()) + "%";
			sql.append(" and (lower(id) like ? escape '!' or lower(name) like ? escape '!'"
					+ " or lower(description) like ? escape '!')");
			args.add(pattern);
			args.add(pattern);
			args.add(pattern);
		}
		if (type != null && type.isBlank() == false) {
			sql.append(" and lower(type) = ?");
			args.add(type.trim().toLowerCase());
		}
		if (location != null && location.isBlank() == false) {
			sql.append(" and lower(location) = ?");
			args.add(location.trim().toLowerCase());
		}
		sql.append(" order by name, location limit ?");
		args.add(limit);
		return jdbc.query(sql.toString(), NODE_MAPPER, args.toArray());
	}

	/** number of nodes per type, ordered by type */
	public Map<String, Integer> countNodesByType() {
		Map<String, Integer> result = new LinkedHashMap<>();
		jdbc.query("select type, count(*) from " + nodesTable + " group by type order by type",
				(RowCallbackHandler) rs -> result.put(rs.getString(1), rs.getInt(2)));
		return result;
	}

	/** ! is the escape character of the LIKE patterns (the same in MySQL, PostgreSQL and H2) */
	static String escapeLike(String text) {
		return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

	public List<LineageNode> findNodes(Collection<String> ids) {
		return queryChunked(nodesSelect + " where id in ", ids, NODE_MAPPER);
	}

	/** edges that lead into one of the nodes */
	public List<LineageEdge> findEdgesInto(Collection<String> nodeIds) {
		return queryChunked(edgesSelect + " where output_node in ", nodeIds, EDGE_MAPPER);
	}

	/** edges that lead out of one of the nodes */
	public List<LineageEdge> findEdgesOutOf(Collection<String> nodeIds) {
		return queryChunked(edgesSelect + " where input_node in ", nodeIds, EDGE_MAPPER);
	}

	private <T> List<T> queryChunked(String sqlPrefix, Collection<String> values, RowMapper<T> mapper) {
		if (values.isEmpty()) {
			return Collections.emptyList();
		}
		List<String> list = new ArrayList<>(values);
		List<T> result = new ArrayList<>();
		for (int from = 0; from < list.size(); from += IN_LIST_CHUNK) {
			List<String> chunk = list.subList(from, Math.min(from + IN_LIST_CHUNK, list.size()));
			String sql = sqlPrefix + "(" + String.join(",", Collections.nCopies(chunk.size(), "?")) + ")";
			result.addAll(jdbc.query(sql, mapper, chunk.toArray()));
		}
		return result;
	}

}
