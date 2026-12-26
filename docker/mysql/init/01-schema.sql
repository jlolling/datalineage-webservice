-- Lineage tables, filled by datalineage-analyse.
-- id is composed of location and name (here: location/name) and is unique; the edges refer to it.

create table nodes (
	id varchar(500) not null,
	name varchar(255) not null,
	location varchar(255),
	type varchar(50) not null,
	responsible varchar(255),
	description text,
	primary key (id)
);

create table edges (
	input_node varchar(500) not null,
	output_node varchar(500) not null,
	type varchar(20) not null,
	name varchar(255)
);

create index edges_input_node on edges (input_node);
create index edges_output_node on edges (output_node);
