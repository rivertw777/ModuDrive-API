package com.moduDrive.storage.adapter.out.s3;

import software.amazon.awssdk.core.exception.AbortedException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.util.function.Predicate;

/** Counts against the S3 circuits: no answer, timeout or 5xx. Not a 404 or a call we aborted ourselves. */
public class S3Unavailable implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable e) {
        return (e instanceof SdkClientException && !(e instanceof AbortedException))
                || (e instanceof S3Exception s3 && s3.statusCode() >= 500);
    }
}
