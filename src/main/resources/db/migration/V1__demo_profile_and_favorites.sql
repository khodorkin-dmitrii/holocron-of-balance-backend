CREATE TABLE profiles (
    id UUID PRIMARY KEY
);

INSERT INTO profiles (id) VALUES ('00000000-0000-0000-0000-000000000001')
ON CONFLICT DO NOTHING;

CREATE TABLE favorites (
    profile_id UUID NOT NULL REFERENCES profiles(id),
    entity_type TEXT NOT NULL CHECK (entity_type IN ('film', 'person')),
    entity_id BIGINT NOT NULL CHECK (entity_id > 0),
    PRIMARY KEY (profile_id, entity_type, entity_id)
);
