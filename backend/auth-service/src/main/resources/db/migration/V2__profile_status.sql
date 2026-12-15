-- Existing Phase 3.1 registrations are ready for the same retry path as new accounts.
ALTER TABLE accounts
    ADD COLUMN profile_status VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    ADD CONSTRAINT valid_profile_status CHECK (profile_status IN ('PENDING', 'CREATED')),
    ADD INDEX pending_profiles (profile_status, user_id);
