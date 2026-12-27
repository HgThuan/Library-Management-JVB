package com.library.catalog.service;

import com.library.catalog.dto.BookRequest;
import com.library.catalog.dto.BookResponse;
import com.library.catalog.entity.Author;
import com.library.catalog.entity.Book;
import com.library.catalog.entity.Category;
import com.library.catalog.repository.AuthorRepository;
import com.library.catalog.repository.BookRepository;
import com.library.catalog.repository.CategoryRepository;
import com.library.common.exception.ConflictException;
import com.library.common.exception.ResourceNotFoundException;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogService {
    private static final Logger log = LoggerFactory.getLogger(CatalogService.class);

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;

    @Transactional
    public BookResponse createBook(BookRequest request) {
        if (bookRepository.existsByIsbn(request.isbn().trim())) {
            throw new ConflictException("Book with ISBN " + request.isbn() + " already exists");
        }

        Author author = authorRepository.findByNameIgnoreCase(request.authorName().trim())
                .orElseGet(() -> authorRepository.save(Author.builder()
                        .name(request.authorName().trim())
                        .build()));

        Category category = categoryRepository.findByNameIgnoreCase(request.categoryName().trim())
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .name(request.categoryName().trim())
                        .build()));

        Book saved = bookRepository.save(Book.builder()
                .isbn(request.isbn().trim())
                .title(request.title().trim())
                .publisher(request.publisher())
                .publishedYear(request.publishedYear())
                .description(request.description())
                .author(author)
                .category(category)
                .build());

        log.info("Created book id={} isbn={}", saved.getId(), saved.getIsbn());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public BookResponse getBookById(String id) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found: " + id));
        return toResponse(book);
    }

    @Transactional(readOnly = true)
    public Page<BookResponse> searchBooks(String keyword, String author, String category, Pageable pageable) {
        String normalizedKeyword = normalize(keyword);
        String normalizedAuthor = normalize(author);
        String normalizedCategory = normalize(category);

        Specification<Book> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (normalizedKeyword != null) {
                String pattern = "%" + normalizedKeyword.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("isbn")), pattern)
                ));
            }
            if (normalizedAuthor != null) {
                Join<Book, Author> authorJoin = root.join("author", JoinType.LEFT);
                predicates.add(cb.like(cb.lower(authorJoin.get("name")), "%" + normalizedAuthor.toLowerCase() + "%"));
            }
            if (normalizedCategory != null) {
                Join<Book, Category> categoryJoin = root.join("category", JoinType.LEFT);
                predicates.add(cb.like(cb.lower(categoryJoin.get("name")), "%" + normalizedCategory.toLowerCase() + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return bookRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Transactional
    public BookResponse updateBook(String id, BookRequest request) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found: " + id));

        if (!book.getIsbn().equals(request.isbn().trim()) && bookRepository.existsByIsbn(request.isbn().trim())) {
            throw new ConflictException("Book with ISBN " + request.isbn() + " already exists");
        }

        Author author = authorRepository.findByNameIgnoreCase(request.authorName().trim())
                .orElseGet(() -> authorRepository.save(Author.builder()
                        .name(request.authorName().trim())
                        .build()));

        Category category = categoryRepository.findByNameIgnoreCase(request.categoryName().trim())
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .name(request.categoryName().trim())
                        .build()));

        book.setIsbn(request.isbn().trim());
        book.setTitle(request.title().trim());
        book.setPublisher(request.publisher());
        book.setPublishedYear(request.publishedYear());
        book.setDescription(request.description());
        book.setAuthor(author);
        book.setCategory(category);

        Book updated = bookRepository.save(book);
        log.info("Updated book id={}", updated.getId());
        return toResponse(updated);
    }

    @Transactional
    public void deleteBook(String id) {
        if (!bookRepository.existsById(id)) {
            throw new ResourceNotFoundException("Book not found: " + id);
        }
        bookRepository.deleteById(id);
        log.info("Deleted book id={}", id);
    }

    private String normalize(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private BookResponse toResponse(Book book) {
        return new BookResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getPublisher(),
                book.getPublishedYear(),
                book.getDescription(),
                book.getAuthor() != null ? book.getAuthor().getName() : null,
                book.getCategory() != null ? book.getCategory().getName() : null,
                book.getCreatedAt(),
                book.getUpdatedAt()
        );
    }
}
