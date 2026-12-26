-- Lineage tables for MySQL (8.0 or later), filled by datalineage-analyse, read by datalineage-webservice.
-- Also used by the MySQL container of this project (docker-compose.yml) and by the tests.

-- One row per node: Talend job, table, view, script, report ...
create table nodes (
	id varchar(500) not null comment 'unique key, composed of location and name (e.g. dwh/dim_customer); the edges refer to it',
	name varchar(255) not null comment 'name that is displayed',
	location varchar(255) comment 'where the node lives, e.g. the database of a table or the Talend project of a job',
	type varchar(50) not null comment 'e.g. Talend Job, Table, View, Python Script, SQL Script, Report',
	responsible varchar(255) comment 'who to ask about the node',
	description text comment 'free text',
	primary key (id)
) default charset = utf8mb4;

-- One row per data flow from input_node to output_node.
-- No foreign keys on purpose: an edge may refer to a node that is not (yet) in nodes; it is shown as unknown.
create table edges (
	input_node varchar(500) not null comment 'id of the node the data comes from',
	output_node varchar(500) not null comment 'id of the node the data goes to',
	type varchar(20) not null comment 'read, write, create',
	name varchar(255) comment 'optional description, e.g. the component'
) default charset = utf8mb4;

create index edges_input_node on edges (input_node);
create index edges_output_node on edges (output_node);
