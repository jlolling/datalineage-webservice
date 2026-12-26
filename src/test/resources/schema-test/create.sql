-- the lineage tables exist only in the schema lineage_prod, not in the default schema of the connection
create schema lineage_prod;
create table lineage_prod.nodes (
	id varchar(500) not null primary key,
	name varchar(255) not null,
	location varchar(255),
	type varchar(50) not null,
	responsible varchar(255),
	description text
);
create table lineage_prod.edges (
	input_node varchar(500) not null,
	output_node varchar(500) not null,
	type varchar(20) not null,
	name varchar(255)
);
