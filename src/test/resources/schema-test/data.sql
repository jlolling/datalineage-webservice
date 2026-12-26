insert into lineage_prod.nodes (id, name, location, type) values
('src/orders', 'orders', 'src', 'Table'),
('etl/load_orders', 'load_orders', 'etl', 'Talend Job'),
('dwh/orders', 'orders', 'dwh', 'Table');
insert into lineage_prod.edges (input_node, output_node, type, name) values
('src/orders', 'etl/load_orders', 'read', 'tDBInput_1'),
('etl/load_orders', 'dwh/orders', 'write', 'tDBOutput_1');
