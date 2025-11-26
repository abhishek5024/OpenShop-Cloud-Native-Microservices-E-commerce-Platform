package com.openshop.productservice.graphql.resolver;

import com.openshop.productservice.graphql.input.ProductFilter;
import com.openshop.productservice.graphql.input.ProductSort;
import com.openshop.productservice.graphql.type.ProductConnection;
import com.openshop.productservice.model.Product;
import com.openshop.productservice.service.ProductService;
import com.openshop.productservice.service.TranslationService;
import graphql.schema.DataFetchingEnvironment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
@Slf4j
public class ProductQueryResolver {

    private final ProductService productService;
    private final TranslationService translationService;

    @QueryMapping
    public Product product(@Argument String id, @Argument String lang, DataFetchingEnvironment env) {
        log.info("GraphQL Query: product(id={}, lang={})", id, lang);

        Long userId = extractUserId(env);
        String role = extractUserRole(env);

        Product product = productService.getProductById(UUID.fromString(id), userId, role);

        // Translate description if language parameter is provided
        if (lang != null && !lang.trim().isEmpty() && product.getDescription() != null) {
            String translatedDescription = translationService.translateDescription(product.getDescription(), lang);
            product.setDescription(translatedDescription);
        }

        return product;
    }

    @QueryMapping
    public ProductConnection products(
            @Argument ProductFilter filter,
            @Argument ProductSort sort,
            @Argument Integer first,
            @Argument String after,
            @Argument String lang,
            DataFetchingEnvironment env) {

        log.info("GraphQL Query: products(filter={}, sort={}, first={}, after={}, lang={})",
                filter, sort, first, after, lang);

        Long userId = extractUserId(env);
        String role = extractUserRole(env);

        List<Product> allProducts = productService.getAllProducts(userId, role);

        // Translate descriptions if language parameter is provided
        if (lang != null && !lang.trim().isEmpty()) {
            allProducts = allProducts.stream()
                    .map(product -> {
                        if (product.getDescription() != null) {
                            String translatedDescription = translationService.translateDescription(product.getDescription(), lang);
                            product.setDescription(translatedDescription);
                        }
                        return product;
                    })
                    .toList();
        }

        return new ProductConnection(
                allProducts.stream()
                        .map(p -> new com.openshop.productservice.graphql.type.ProductEdge(p, p.getId().toString()))
                        .toList(),
                new com.openshop.productservice.graphql.type.PageInfo(false, false, null, null),
                allProducts.size()
        );
    }

    @QueryMapping
    public List<Product> myProducts(
            @Argument ProductFilter filter,
            @Argument ProductSort sort,
            @Argument String lang,
            DataFetchingEnvironment env) {

        log.info("GraphQL Query: myProducts(filter={}, sort={}, lang={})", filter, sort, lang);

        Long userId = extractUserId(env);
        String role = extractUserRole(env);

        if (!"SELLER".equalsIgnoreCase(role)) {
            throw new com.openshop.productservice.exception.UnauthorizedException(
                    "Only sellers can access myProducts");
        }

        List<Product> products = productService.getSellerProducts(userId);

        // Translate descriptions if language parameter is provided
        if (lang != null && !lang.trim().isEmpty()) {
            products = products.stream()
                    .map(product -> {
                        if (product.getDescription() != null) {
                            String translatedDescription = translationService.translateDescription(product.getDescription(), lang);
                            product.setDescription(translatedDescription);
                        }
                        return product;
                    })
                    .toList();
        }

        return products;
    }

    @QueryMapping
    public ProductConnection searchProducts(
            @Argument String query,
            @Argument String category,
            @Argument Integer first,
            @Argument String after,
            @Argument String lang,
            DataFetchingEnvironment env) {

        log.info("GraphQL Query: searchProducts(query={}, category={}, first={}, after={}, lang={})",
                query, category, first, after, lang);

        Long userId = extractUserId(env);
        String role = extractUserRole(env);

        List<Product> allProducts = productService.getAllProducts(userId, role);
        List<Product> filtered = allProducts.stream()
                .filter(p -> p.getName().toLowerCase().contains(query.toLowerCase()) ||
                        (p.getDescription() != null && p.getDescription().toLowerCase().contains(query.toLowerCase())))
                .toList();

        // Translate descriptions if language parameter is provided
        if (lang != null && !lang.trim().isEmpty()) {
            filtered = filtered.stream()
                    .map(product -> {
                        if (product.getDescription() != null) {
                            String translatedDescription = translationService.translateDescription(product.getDescription(), lang);
                            product.setDescription(translatedDescription);
                        }
                        return product;
                    })
                    .toList();
        }

        return new ProductConnection(
                filtered.stream()
                        .map(p -> new com.openshop.productservice.graphql.type.ProductEdge(p, p.getId().toString()))
                        .toList(),
                new com.openshop.productservice.graphql.type.PageInfo(false, false, null, null),
                filtered.size()
        );
    }

    private Long extractUserId(DataFetchingEnvironment env) {
        try {
            String userIdStr = env.getGraphQlContext().get("X-User-Id");
            return userIdStr != null ? Long.parseLong(userIdStr) : null;
        } catch (Exception e) {
            log.warn("Failed to extract user ID from context", e);
            return null;
        }
    }

    private String extractUserRole(DataFetchingEnvironment env) {
        try {
            return env.getGraphQlContext().get("X-User-Role");
        } catch (Exception e) {
            log.warn("Failed to extract user role from context", e);
            return null;
        }
    }
}
