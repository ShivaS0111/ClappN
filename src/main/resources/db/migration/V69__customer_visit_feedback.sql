CREATE TABLE customer_visit_feedback (
    booking_id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    rating TINYINT NOT NULL,
    feedback VARCHAR(1000) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_feedback_booking FOREIGN KEY (booking_id) REFERENCES booking_details(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_user FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE CASCADE,
    CONSTRAINT chk_visit_rating CHECK (rating BETWEEN 1 AND 5)
);
