package com.library.catalog;

import com.library.catalog.dto.BookRequest;
import com.library.catalog.dto.BookResponse;
import com.library.catalog.entity.Author;
import com.library.catalog.entity.Book;
import com.library.catalog.entity.Category;
import com.library.catalog.repository.AuthorRepository;
import com.library.catalog.repository.BookRepository;
import com.library.catalog.repository.CategoryRepository;
import com.library.catalog.service.CatalogService;
import com.library.common.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    @Mock
    private BookRepository bookRepository;
    @Mock
    private AuthorRepository authorRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @InjectMocks
    private CatalogService catalogService;

    @Test
    void createBook_createsAuthorCategoryAndBook() {
        BookRequest request = new BookRequest(
                "978-0-13-235088-4", "Clean Code", "Prentice Hall", 2008,
                "Agile software craftsmanship", "Robert C. Martin", "Software Engineering"
        );
        Author author = Author.builder().id("a1").name("Robert C. Martin").build();
        Category category = Category.builder().id("c1").name("Software Engineering").build();
        Book saved = Book.builder()
                .id("b1")
                .isbn(request.isbn())
                .title(request.title())
                .author(author)
                .category(category)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(bookRepository.existsByIsbn(request.isbn())).thenReturn(false);
        when(authorRepository.findByNameIgnoreCase("Robert C. Martin")).thenReturn(Optional.empty());
        when(authorRepository.save(any(Author.class))).thenReturn(author);
        when(categoryRepository.findByNameIgnoreCase("Software Engineering")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).thenReturn(category);
        when(bookRepository.save(any(Book.class))).thenReturn(saved);

        BookResponse response = catalogService.createBook(request);

        assertThat(response.id()).isEqualTo("b1");
        assertThat(response.authorName()).isEqualTo("Robert C. Martin");
        assertThat(response.categoryName()).isEqualTo("Software Engineering");
    }

    @Test
    void createBook_duplicateIsbn_throwsConflict() {
        BookRequest request = new BookRequest("978-0-13-235088-4", "Clean Code", null, 2008, null, "Uncle Bob", "SE");
        when(bookRepository.existsByIsbn(request.isbn())).thenReturn(true);

        assertThatThrownBy(() -> catalogService.createBook(request))
                .isInstanceOf(ConflictException.class);
    }
}
