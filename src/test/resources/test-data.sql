-- a cycle: job_a writes table_b, job_b reads table_b and writes table_a, the source of job_a
insert into nodes (id, name, location, type) values
('cycle/table_a', 'table_a', 'cycle', 'Table'),
('cycle/job_a', 'job_a', 'cycle', 'Talend Job'),
('cycle/job_b', 'job_b', 'cycle', 'Talend Job');
insert into edges (input_node, output_node, type, name) values
('cycle/table_a', 'cycle/job_a', 'read', 'tDBInput_1'),
('cycle/job_a', 'cycle/table_b', 'write', 'tDBOutput_1'),
('cycle/table_b', 'cycle/job_b', 'read', 'tDBInput_1'),
('cycle/job_b', 'cycle/table_a', 'write', 'tDBOutput_1');
-- cycle/table_b is missing in nodes on purpose
