-- Lineage tables for PostgreSQL, filled by datalineage-analyse, read by datalineage-webservice.
-- Creates the tables in the current schema (search_path); the script can be run again.

-- One row per node: Talend job, table, view, script, report ...
create table if not exists nodes (
	id varchar(500) not null,
	name varchar(255) not null,
	location varchar(255),
	type varchar(50) not null,
	responsible varchar(255),
	description text,
	constraint nodes_pk primary key (id)
);

comment on table nodes is 'Nodes of the data lineage: Talend jobs, tables, views, scripts, reports ...';
comment on column nodes.id is 'unique key, composed of location and name (e.g. dwh/dim_customer); the edges refer to it';
comment on column nodes.name is 'name that is displayed';
comment on column nodes.location is 'where the node lives, e.g. the database of a table or the Talend project of a job';
comment on column nodes.type is 'e.g. Talend Job, Table, View, Python Script, SQL Script, Report';
comment on column nodes.responsible is 'who to ask about the node';
comment on column nodes.description is 'free text';

-- One row per data flow from input_node to output_node.
-- No foreign keys on purpose: an edge may refer to a node that is not (yet) in nodes; it is shown as unknown.
create table if not exists edges (
	input_node varchar(500) not null,
	output_node varchar(500) not null,
	type varchar(20) not null,
	name varchar(255)
);

comment on table edges is 'Data flows between the nodes of the data lineage';
comment on column edges.input_node is 'id of the node the data comes from';
comment on column edges.output_node is 'id of the node the data goes to';
comment on column edges.type is 'read, write, create';
comment on column edges.name is 'optional description, e.g. the component';

create index if not exists edges_input_node on edges (input_node);
create index if not exists edges_output_node on edges (output_node);
