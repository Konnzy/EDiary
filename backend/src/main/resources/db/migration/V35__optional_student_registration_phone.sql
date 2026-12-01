ALTER TABLE registration_request
    ALTER COLUMN request_phone DROP NOT NULL,
    ADD CONSTRAINT chk_registration_phone_required_for_adults
        CHECK (requested_role = 'STUDENT' OR request_phone IS NOT NULL);
