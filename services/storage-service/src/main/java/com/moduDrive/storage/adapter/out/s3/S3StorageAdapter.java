package com.moduDrive.storage.adapter.out.s3;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.storage.application.port.out.DeleteBlocksPort;
import com.moduDrive.storage.application.port.out.FindUploadedBlocksPort;
import com.moduDrive.storage.application.port.out.RetrieveBlocksPort;
import com.moduDrive.storage.config.StorageProperties;
import com.moduDrive.storage.domain.model.Blocks;
import com.moduDrive.storage.exception.StorageExceptionCase;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.opentelemetry.context.Context;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumAlgorithm;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Slf4j
@PersistenceAdapter
class S3StorageAdapter implements RetrieveBlocksPort, DeleteBlocksPort, FindUploadedBlocksPort {

    static final int LOOKUP_PARALLELISM = 8;
    /** From this many hashes, list the owner's blocks instead of a HEAD each. */
    static final int LIST_MIN_HASHES = 512;
    /** Past this many pages per hash, a range falls back to HEADs: the owner's blocks are dense there. */
    static final int HASHES_PER_LIST_PAGE = 4;
    // Guards against a malformed version pre-allocating a huge list.
    private static final int MAX_BLOCK_COUNT = 100_000;

    private final S3Client s3Client;
    private final StorageProperties properties;
    private final S3Path lookup;
    private final S3Path read;
    private final S3Path delete;

    private final int readAhead;

    S3StorageAdapter(S3Client s3Client, StorageProperties properties,
                     CircuitBreakerRegistry circuitBreakerRegistry, BulkheadRegistry bulkheadRegistry) {
        this.s3Client = s3Client;
        this.properties = properties;
        this.lookup = S3Path.of("s3Lookup", circuitBreakerRegistry, bulkheadRegistry);
        this.read = S3Path.of("s3Read", circuitBreakerRegistry, bulkheadRegistry);
        this.delete = S3Path.of("s3Delete", circuitBreakerRegistry, bulkheadRegistry);
        this.readAhead = Math.max(1, properties.getDownloadReadAhead());
    }

    /** One bulkhead and circuit per path, so one failing path doesn't refuse the others. */
    private record S3Path(Bulkhead bulkhead, CircuitBreaker circuitBreaker) {
        static S3Path of(String name, CircuitBreakerRegistry circuitBreakers, BulkheadRegistry bulkheads) {
            return new S3Path(bulkheads.bulkhead(name), circuitBreakers.circuitBreaker(name));
        }
    }

    private <T> T callS3(S3Path path, Supplier<T> call) {
        try {
            return Bulkhead.decorateSupplier(path.bulkhead(),
                    CircuitBreaker.decorateSupplier(path.circuitBreaker(), call)).get();
        } catch (CallNotPermittedException | BulkheadFullException e) {
            log.warn("S3 call refused: {}", e.toString());
            throw new BusinessException(StorageExceptionCase.STORAGE_UNAVAILABLE);
        }
    }

    /** Only blocks stored with a SHA-256 checksum count. Any lookup failure fails the whole answer. */
    @Override
    public Map<String, Integer> findUploaded(UUID ownerId, Collection<String> hashes) {
        if (hashes.isEmpty()) {
            return Map.of();
        }
        if (hashes.size() < LIST_MIN_HASHES) {
            return headUploaded(ownerId, hashes);
        }
        Map<Character, TreeSet<String>> byRange = new TreeMap<>();
        hashes.forEach(hash -> byRange.computeIfAbsent(hash.charAt(0), c -> new TreeSet<>()).add(hash));
        List<TreeSet<String>> ranges = List.copyOf(byRange.values());

        AtomicInteger pagesLeft = new AtomicInteger(ranges.size() + hashes.size() / HASHES_PER_LIST_PAGE);
        List<Map<String, Integer>> listed = inParallel(ownerId, ranges.stream()
                .<Callable<Map<String, Integer>>>map(range -> () -> listRange(ownerId, range, pagesLeft)).toList());
        Map<String, Integer> uploaded = new HashMap<>();
        List<String> unlisted = new ArrayList<>();
        for (int i = 0; i < ranges.size(); i++) {
            if (listed.get(i) != null) {
                uploaded.putAll(listed.get(i));
            } else {
                unlisted.addAll(ranges.get(i));
            }
        }

        uploaded.putAll(headUploaded(ownerId, unlisted));
        return uploaded;
    }

    private Map<String, Integer> headUploaded(UUID ownerId, Collection<String> hashes) {
        if (hashes.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> uploaded = new HashMap<>();
        List<String> asked = List.copyOf(hashes);
        List<Optional<Integer>> sizes = inParallel(ownerId,
                asked.stream().<Callable<Optional<Integer>>>map(hash -> () -> uploadedSize(Blocks.key(ownerId, hash), hash)).toList());
        for (int i = 0; i < asked.size(); i++) {
            int k = i;
            sizes.get(i).ifPresent(size -> uploaded.put(asked.get(k), size));
        }
        return uploaded;
    }

    /** Null when the page budget ran out first. */
    private Map<String, Integer> listRange(UUID ownerId, NavigableSet<String> range, AtomicInteger pagesLeft) {
        String ownerPrefix = Blocks.key(ownerId, "");
        String first = Blocks.key(ownerId, range.first());
        String last = Blocks.key(ownerId, range.last());
        Map<String, Integer> uploaded = new HashMap<>();
        String token = null;
        while (true) {
            if (pagesLeft.decrementAndGet() < 0) {
                return null;
            }
            ListObjectsV2Request.Builder builder = ListObjectsV2Request.builder()
                    .bucket(properties.getS3().getBucket())
                    .prefix(ownerPrefix + range.first().charAt(0));
            // Exclusive, because the first hash's own key minus one character sorts just before it.
            ListObjectsV2Request request = (token == null
                    ? builder.startAfter(first.substring(0, first.length() - 1))
                    : builder.continuationToken(token)).build();
            ListObjectsV2Response page = callS3(lookup, () -> s3Client.listObjectsV2(request));
            for (S3Object object : page.contents()) {
                String hash = object.key().substring(ownerPrefix.length());
                if (range.contains(hash) && object.checksumAlgorithm().contains(ChecksumAlgorithm.SHA256)) {
                    uploaded.put(hash, Math.toIntExact(object.size()));
                }
            }
            if (!Boolean.TRUE.equals(page.isTruncated()) || page.contents().isEmpty()
                    || page.contents().getLast().key().compareTo(last) >= 0) {
                return uploaded;
            }
            token = page.nextContinuationToken();
        }
    }

    private <T> List<T> inParallel(UUID ownerId, List<Callable<T>> lookups) {
        Semaphore inFlight = new Semaphore(LOOKUP_PARALLELISM);
        // taskWrapping carries the trace into the virtual threads.
        ExecutorService executor = Context.taskWrapping(Executors.newVirtualThreadPerTaskExecutor());
        try {
            List<Future<T>> futures = new ArrayList<>(lookups.size());
            for (Callable<T> lookup : lookups) {
                futures.add(executor.submit(() -> {
                    inFlight.acquire();
                    try {
                        return lookup.call();
                    } finally {
                        inFlight.release();
                    }
                }));
            }
            List<T> results = new ArrayList<>(futures.size());
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof BusinessException business) {
                throw business;
            }
            log.warn("Failed to look up uploaded blocks of owner {}: {}", ownerId, e.getCause().toString());
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        } finally {

            executor.shutdownNow();
        }
    }

    private Optional<Integer> uploadedSize(String key, String hash) {
        HeadObjectResponse head;
        try {
            head = callS3(lookup, () -> s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(properties.getS3().getBucket())
                    .key(key)
                    .checksumMode(ChecksumMode.ENABLED)
                    .build()));
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
        return Blocks.sha256Base64(hash).equals(head.checksumSHA256())
                ? Optional.of(Math.toIntExact(head.contentLength()))
                : Optional.empty();
    }

    /** HEAD, then a delete conditional on its ETag, so a write after {@code decidedAt} is kept. */
    @Override
    public void deleteUnlessRewritten(String key, Instant decidedAt) {
        String bucket = properties.getS3().getBucket();
        HeadObjectResponse head;
        try {
            head = callS3(delete, () -> s3Client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build()));
        } catch (BusinessException e) {
            throw e;
        } catch (S3Exception e) {
            // NoSuchKeyException, or a bare 404: HEAD has no body to carry an error code.
            if (e.statusCode() == 404) {
                return;
            }
            log.error("Failed to look up block {} before deleting it", key, e);
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        } catch (RuntimeException e) {
            log.error("Failed to look up block {} before deleting it", key, e);
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        }
        // LastModified has second precision; a write in the same second counts as after.
        if (!head.lastModified().isBefore(decidedAt.truncatedTo(ChronoUnit.SECONDS))) {
            return;
        }
        try {
            callS3(delete, () -> s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .ifMatch(head.eTag())
                    .build()));
        } catch (BusinessException e) {
            throw e;
        } catch (S3Exception e) {
            if (e.statusCode() == 412) {
                return; // rewritten after the HEAD: the new upload keeps it
            }
            log.error("Failed to delete block {}", key, e);
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        }
    }

    @Override
    public List<byte[]> retrieveBlocks(List<String> keys) {
        requireWithinBlockCountLimit(keys);
        List<byte[]> blocks = new ArrayList<>(keys.size());
        for (String key : keys) {
            blocks.add(fetchBlock(key));
        }
        return blocks;
    }

    @Override
    public void streamBlocks(List<String> keys, OutputStream out) {
        requireWithinBlockCountLimit(keys);
        // taskWrapping carries the trace into the virtual threads.
        ExecutorService executor = Context.taskWrapping(Executors.newVirtualThreadPerTaskExecutor());
        Deque<Future<byte[]>> ahead = new ArrayDeque<>();
        int submitted = 0;
        try {
            for (String key : keys) {
                while (submitted < keys.size() && ahead.size() < readAhead) {
                    String next = keys.get(submitted++);
                    ahead.add(executor.submit(() -> fetchBlock(next)));
                }
                out.write(awaitBlock(ahead.poll(), key));
            }
        } catch (IOException e) {
            throw new RuntimeException("streaming download failed", e);
        } finally {
            // Not shutdownNow, because an interrupted GET would count against the s3Read circuit.
            executor.shutdown();
        }
    }

    /** A read-ahead block S3 refused is fetched once more. */
    private byte[] awaitBlock(Future<byte[]> fetched, String key) {
        try {
            return fetched.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof BusinessException business
                    && business.getExceptionCase() == StorageExceptionCase.STORAGE_UNAVAILABLE) {
                return fetchBlock(key);
            }
            if (e.getCause() instanceof BusinessException business) {
                throw business;
            }
            log.warn("Failed to read block {}: {}", key, e.getCause().toString());
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        }
    }

    private static void requireWithinBlockCountLimit(List<String> keys) {
        if (keys.size() > MAX_BLOCK_COUNT) {
            throw new BusinessException(StorageExceptionCase.TOO_MANY_BLOCKS);
        }
    }

    /** The read seat isn't held while a slow client takes the bytes. Corrupted bytes are never sent. */
    private byte[] fetchBlock(String key) {
        byte[] block;
        try {
            block = callS3(read, () -> s3Client.getObjectAsBytes(
                    GetObjectRequest.builder()
                            .bucket(properties.getS3().getBucket())
                            .key(key)
                            .build()
            ).asByteArray());
        } catch (SdkException e) {
            log.warn("Failed to read block {}: {}", key, e.toString());

            boolean mayPass = !(e instanceof S3Exception s3) || s3.statusCode() >= 500;
            throw new BusinessException(mayPass ? StorageExceptionCase.STORAGE_UNAVAILABLE : StorageExceptionCase.STORAGE_ERROR);
        }
        String hash = key.substring(key.lastIndexOf('/') + 1);
        if (!hash.equals(sha256Hex(block))) {
            log.error("Block {} doesn't match its hash", key);
            throw new BusinessException(StorageExceptionCase.STORAGE_ERROR);
        }
        return block;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
