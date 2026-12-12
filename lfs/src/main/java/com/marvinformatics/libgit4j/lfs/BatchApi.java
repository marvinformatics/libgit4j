package com.marvinformatics.libgit4j.lfs;

import feign.HeaderMap;
import feign.Headers;
import feign.Request;
import feign.RequestLine;
import feign.Response;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * The Git LFS batch API and the basic transfer adapter, as Feign calls them: the batch request on the
 * endpoint, then each action's {@code href} with the action's headers.
 */
interface BatchApi {

  String MEDIA_TYPE = "application/vnd.git-lfs+json";

  @RequestLine("POST /objects/batch")
  @Headers({"Accept: " + MEDIA_TYPE, "Content-Type: " + MEDIA_TYPE})
  BatchResponse batch(@HeaderMap Map<String, String> headers, BatchRequest request, Request.Options options)
      throws IOException;

  @RequestLine("GET")
  Response download(URI href, @HeaderMap Map<String, String> headers, Request.Options options)
      throws IOException;

  @RequestLine("PUT")
  @Headers("Content-Type: application/octet-stream")
  void upload(URI href, @HeaderMap Map<String, String> headers, byte[] content, Request.Options options)
      throws IOException;

  @RequestLine("POST")
  @Headers({"Accept: " + MEDIA_TYPE, "Content-Type: " + MEDIA_TYPE})
  void verify(URI href, @HeaderMap Map<String, String> headers, LfsObject object, Request.Options options)
      throws IOException;

  record LfsObject(String oid, long size) {}

  record BatchRequest(String operation, List<String> transfers, List<LfsObject> objects, String hashAlgo) {}

  record BatchResponse(String transfer, List<BatchObject> objects) {}

  record BatchObject(String oid, long size, Map<String, Action> actions, ObjectError error) {}

  record Action(String href, Map<String, String> header) {}

  record ObjectError(int code, String message) {}
}
