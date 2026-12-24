-- A replacement transfer inherits the original elapsed time and deadline.
GRANT UPDATE(submitted,deadline) ON workflow.requests TO core_user;
CREATE UNIQUE INDEX one_current_review ON workflow.requests(reference)
    WHERE task IS NOT NULL OR status='RETURNED';
