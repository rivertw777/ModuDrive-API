package com.moduDrive.storage.application.port.out;

import java.io.OutputStream;
import java.util.List;

public interface RetrieveBlocksPort {

    List<byte[]> retrieveBlocks(List<String> keys);

    void streamBlocks(List<String> keys, OutputStream out);
}
