package com.autoops.cloud;

import java.util.List;

public interface CloudProviderAdapter {
  String provider();
  List<CloudResource> discoverResources(String credentials);
}

