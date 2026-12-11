-- Demo seed data: two tenants. All demo users share the password: Password123!
-- NEVER use these credentials outside local/demo environments.

INSERT INTO organizations (name, slug) VALUES ('Acme Corp', 'acme'), ('Globex Inc', 'globex');

INSERT INTO users (org_id, email, password_hash, full_name, role)
SELECT o.id, u.email, '$2b$10$Ro6dRcUg2qJQGDC2x61bdeXj8c2L.MydGAFM/V4lePE5VteonMRDa', u.full_name, u.role
FROM (VALUES
    ('acme',   'admin@acme.test',     'Ada Admin',      'ADMIN'),
    ('acme',   'agent@acme.test',     'Alex Agent',     'AGENT'),
    ('acme',   'agent2@acme.test',    'Jordan Agent',   'AGENT'),
    ('acme',   'customer@acme.test',  'Casey Customer', 'CUSTOMER'),
    ('acme',   'customer2@acme.test', 'Riley Customer', 'CUSTOMER'),
    ('globex', 'admin@globex.test',   'Gina Admin',     'ADMIN'),
    ('globex', 'agent@globex.test',   'Gus Agent',      'AGENT'),
    ('globex', 'customer@globex.test','Grace Customer', 'CUSTOMER')
) AS u(org_slug, email, full_name, role)
JOIN organizations o ON o.slug = u.org_slug;

-- 36 Acme tickets (enough for pagination), 10 Globex tickets.
INSERT INTO tickets (org_id, title, description, status, priority, requester_id, assignee_id, created_at, updated_at)
SELECT (SELECT id FROM organizations WHERE slug = 'acme'),
       (ARRAY['Cannot log in to customer portal', 'Invoice shows wrong amount', 'Password reset email not received',
              'Export to CSV times out', 'Feature request: dark mode', 'API returns 500 on /orders',
              'Two-factor code rejected', 'Billing address cannot be updated', 'Slow dashboard load',
              'Webhook deliveries failing', 'Mobile app crashes on startup', 'Need to add a new team member'])[1 + (g % 12)]
           || ' (ACME-' || g || ')',
       'Seeded Acme ticket #' || g || '. Steps to reproduce and details would go here.',
       (ARRAY['OPEN', 'IN_PROGRESS', 'WAITING_ON_CUSTOMER', 'RESOLVED', 'CLOSED'])[1 + (g % 5)],
       (ARRAY['LOW', 'MEDIUM', 'HIGH', 'URGENT'])[1 + (g % 4)],
       CASE WHEN g % 2 = 0 THEN (SELECT id FROM users WHERE email = 'customer@acme.test')
            ELSE (SELECT id FROM users WHERE email = 'customer2@acme.test') END,
       CASE WHEN g % 3 = 0 THEN NULL
            WHEN g % 3 = 1 THEN (SELECT id FROM users WHERE email = 'agent@acme.test')
            ELSE (SELECT id FROM users WHERE email = 'agent2@acme.test') END,
       now() - make_interval(hours => g * 7),
       now() - make_interval(hours => g * 3)
FROM generate_series(1, 36) AS g;

INSERT INTO tickets (org_id, title, description, status, priority, requester_id, assignee_id, created_at, updated_at)
SELECT (SELECT id FROM organizations WHERE slug = 'globex'),
       (ARRAY['Globex SSO misconfigured', 'Quarterly report missing data', 'Printer integration broken',
              'Contract renewal question', 'Data retention policy request'])[1 + (g % 5)] || ' (GLX-' || g || ')',
       'Seeded Globex ticket #' || g || '. Confidential to Globex.',
       (ARRAY['OPEN', 'IN_PROGRESS', 'RESOLVED'])[1 + (g % 3)],
       (ARRAY['LOW', 'MEDIUM', 'HIGH', 'URGENT'])[1 + (g % 4)],
       (SELECT id FROM users WHERE email = 'customer@globex.test'),
       CASE WHEN g % 2 = 0 THEN (SELECT id FROM users WHERE email = 'agent@globex.test') END,
       now() - make_interval(hours => g * 11),
       now() - make_interval(hours => g * 5)
FROM generate_series(1, 10) AS g;

-- Audit: creation event for every ticket, assignment event for assigned ones.
INSERT INTO audit_events (org_id, ticket_id, actor_id, action, field, old_value, new_value, created_at)
SELECT t.org_id, t.id, t.requester_id, 'TICKET_CREATED', NULL, NULL, t.title, t.created_at FROM tickets t;

INSERT INTO audit_events (org_id, ticket_id, actor_id, action, field, old_value, new_value, created_at)
SELECT t.org_id, t.id,
       (SELECT a.id FROM users a WHERE a.org_id = t.org_id AND a.role = 'ADMIN' LIMIT 1),
       'ASSIGNEE_CHANGED', 'assignee', NULL, u.full_name, t.created_at + interval '30 minutes'
FROM tickets t JOIN users u ON u.id = t.assignee_id;

INSERT INTO audit_events (org_id, ticket_id, actor_id, action, field, old_value, new_value, created_at)
SELECT t.org_id, t.id, t.assignee_id, 'STATUS_CHANGED', 'status', 'OPEN', t.status, t.updated_at
FROM tickets t WHERE t.status <> 'OPEN' AND t.assignee_id IS NOT NULL;

-- A few comments (public + internal) on recent Acme tickets.
INSERT INTO ticket_comments (ticket_id, author_id, body, internal, created_at)
SELECT t.id, t.requester_id, 'Any update on this? It is blocking our team.', FALSE, t.created_at + interval '1 hour'
FROM tickets t WHERE t.org_id = (SELECT id FROM organizations WHERE slug = 'acme') AND t.assignee_id IS NOT NULL;

INSERT INTO ticket_comments (ticket_id, author_id, body, internal, created_at)
SELECT t.id, t.assignee_id, 'Internal note: reproduced on staging, escalating to engineering.', TRUE,
       t.created_at + interval '2 hours'
FROM tickets t WHERE t.assignee_id IS NOT NULL;

INSERT INTO audit_events (org_id, ticket_id, actor_id, action, field, old_value, new_value, created_at)
SELECT t.org_id, c.ticket_id, c.author_id, 'COMMENT_ADDED', CASE WHEN c.internal THEN 'internal' ELSE 'public' END,
       NULL, left(c.body, 80), c.created_at
FROM ticket_comments c JOIN tickets t ON t.id = c.ticket_id;
