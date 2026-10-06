CREATE TABLE anime_item(

    id BIGSERIAL PRIMARY KEY,
    name varchar(255) NOT NULL,
    quantity_ep INTEGER NOT NULL,
    demography varchar(255) NOT NULL


    CONSTRAINT chk_anime_item_demography CHECK (demography IN ('SHONEN', 'SEINEN', 'SHOUJO', 'JOSEI'))

);