-- Synthetic fixture for an empty exam_flow_test schema.
INSERT INTO user (id, username, password, role, is_first_login)
VALUES (71000, 'demo_student', MD5('demo-student-only'), 'student', 0);
INSERT INTO question (id, title, option_a, option_b, option_c, option_d, answer, category)
VALUES (71001, '2 + 3 = ?', '5', '6', '7', '8', 'A', 'demo'),
       (71002, '6 - 2 = ?', '3', '4', '5', '6', 'B', 'demo');
INSERT INTO exam (id, exam_name, admin_id, duration)
SELECT 71003, 'Demo arithmetic', id, 15 FROM user WHERE username = 'admin';
INSERT INTO exam (id, exam_name, admin_id)
SELECT 71004, 'Untimed practice', id FROM user WHERE username = 'admin';
INSERT INTO exam_question (exam_id, question_id, sort_order, score)
VALUES (71003, 71001, 1, 5), (71003, 71002, 2, 5), (71004, 71001, 1, 5);
