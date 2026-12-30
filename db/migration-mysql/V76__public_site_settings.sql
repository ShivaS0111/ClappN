-- Published public website theme and content mode, chosen by Clapp admin.
CREATE TABLE public_site_setting (
    id BIGINT NOT NULL PRIMARY KEY,
    theme VARCHAR(32) NOT NULL,
    content_mode VARCHAR(32) NOT NULL,
    visitor_theme_switch BOOLEAN NOT NULL DEFAULT TRUE,
    visitor_content_switch BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO public_site_setting (id, theme, content_mode, visitor_theme_switch, visitor_content_switch)
VALUES (1, 'harbor', 'detailed', TRUE, TRUE);
