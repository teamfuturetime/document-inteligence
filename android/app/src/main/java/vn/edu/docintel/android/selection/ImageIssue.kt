package vn.edu.docintel.android.selection

enum class ImageIssue {
    UNSUPPORTED_TYPE, INVALID_IMAGE, EMPTY, TOO_LARGE, TOO_MANY_PIXELS,
    PERMISSION_LOST, UNREADABLE, PROVIDER_FAILURE,
}

/** Contains no provider exception message, raw URI, filename or image data. */
class ImageSelectionException(val issue: ImageIssue) : Exception(issue.name)
