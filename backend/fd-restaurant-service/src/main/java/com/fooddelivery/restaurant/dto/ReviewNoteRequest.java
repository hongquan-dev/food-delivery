package com.fooddelivery.restaurant.dto;

/**
 * Body of {@code POST /restaurant/admin/restaurants/{id}/reject} and {@code .../suspend}, read with
 * {@code request.getBody(ReviewNoteRequest.class)}.
 *
 * <p>Checked by {@code schemas/review-note.json} (structure) then {@code AdminRestaurantValidator} (required, length),
 * both on {@link #normalized()}, the form the service stores.
 *
 * @param note reason shown to the owner, 1-1000 characters once trimmed
 */
public record ReviewNoteRequest(String note) {

    // Copy with the note trimmed, e.g. "  Ảnh mờ  " -> "Ảnh mờ". A null note stays null
    public ReviewNoteRequest normalized() {
        return new ReviewNoteRequest(note == null ? null : note.strip());
    }
}
