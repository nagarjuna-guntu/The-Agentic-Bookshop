package com.bookshop.agent.application;

import com.bookshop.agent.persistence.BookSelection;
import com.bookshop.agent.persistence.BookSelectionStore;
import com.bookshop.agent.web.BookChoice;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

@Service
public class BookSelectionService {
    private final BookSelectionStore selectionStore;

    public BookSelectionService(BookSelectionStore selectionStore) {
        this.selectionStore = selectionStore;
    }

    public void saveOrReplaceForSession(String sessionId, List<BookChoice> choices) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.notNull(choices, "Book choices must not be null.");
        Assert.isTrue(choices.size() <= 5, "At most five book choices are supported.");
        List<BookSelection> selections = IntStream.range(0, choices.size())
                .mapToObj(position -> {
                    var choice = choices.get(position);
                    return new BookSelection(
                            choice.selectionId(),
                            choice.isbn(),
                            choice.title(),
                            choice.author(),
                            choice.price(),
                            choice.publisher(),
                            position);
                })
                .toList();
        // An empty list intentionally clears the previous result snapshot.
        selectionStore.replaceForSession(sessionId, selections);
    }

    public List<BookChoice> loadSavedBookChoicesForSession(String sessionId) {
        Assert.hasText(sessionId, "Session ID must not be blank.");

        return selectionStore.findForSession(sessionId).stream()
                .map(selection -> new BookChoice(
                        selection.selectionId(),
                        selection.isbn(),
                        selection.title(),
                        selection.author(),
                        selection.price(),
                        selection.publisher())
                )
                .toList();
    }

    public BookSelection findByIsbn(String sessionId, String isbn) {
        Assert.hasText(sessionId, "Session ID must not be blank.");
        Assert.hasText(isbn, "ISBN must not be blank.");

        String requestedIsbn = isbn.strip();
        return selectionStore.findForSession(sessionId).stream()
                .filter(selection -> selection.isbn().equals(requestedIsbn))
                .findFirst()
                .orElseThrow();
    }

    public void clear(String sessionId) {
        saveOrReplaceForSession(sessionId, List.of());
    }
}
