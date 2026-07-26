package com.rmagnocopilot.offgridintj.runtime;

import java.util.List;

public final class RuntimeManifest {
    public int schemaVersion;
    public List<RuntimeDescriptor> runtimes;

    public static final class RuntimeDescriptor {
        public String id;
        public String fileName;
        public String sha256;
        public String sourceTag;
    }
}
