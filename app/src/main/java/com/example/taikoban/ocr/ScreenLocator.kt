package com.example.taikoban.ocr

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.DMatch
import org.opencv.core.Mat
import org.opencv.core.MatOfDMatch
import org.opencv.core.MatOfKeyPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.features2d.DescriptorMatcher
import org.opencv.features2d.ORB
import org.opencv.imgproc.Imgproc

/** A screen [ScreenLocator] can find: a grey reference image, its ORB features, and how strict to be. */
interface LocatorReference {
    val reference: Mat
    val keypoints: MatOfKeyPoint
    val descriptors: Mat
    /** Lowe ratio for keeping a match. */
    val ratio: Double
    val minInliers: Int
    /** Area of [reference] that must correlate after warping (see [ScreenLocator.match]), and how well. */
    val verifyRect: org.opencv.core.Rect
    val minVerify: Double
    /** Fit only rotation, scale and shift, for references matched along a thin band (see SelectProfile). */
    val similarityOnly: Boolean get() = false
    val referenceWidth: Int get() = reference.cols()
    val referenceHeight: Int get() = reference.rows()
}

/**
 * Finds a profile's results panel in a photo and warps the photo into the profile's reference
 * coordinates. Handles screenshots and angled/rotated/cropped phone photos alike.
 */
class ScreenLocator {
    private val orb = ORB.create(GameProfile.ORB_FEATURES)
    private val matcher = DescriptorMatcher.create(DescriptorMatcher.BRUTEFORCE_HAMMING)

    class Features(val gray: Mat, val keypoints: MatOfKeyPoint, val descriptors: Mat)

    /** [verify] is how well the reference's verify area lined up after warping (1 is perfect). */
    class Match(val homography: Mat?, val inliers: Int, val verify: Double = 0.0)

    fun features(gray: Mat): Features {
        val kp = MatOfKeyPoint()
        val desc = Mat()
        orb.detectAndCompute(gray, Mat(), kp, desc)
        return Features(gray, kp, desc)
    }

    /** Homography photo -> reference, or null homography if the match is too weak. */
    fun match(profile: LocatorReference, photo: Features): Match {
        val photoGray = photo.gray
        if (photo.descriptors.empty() || photo.descriptors.rows() < 8) return Match(null, 0)
        val knn = mutableListOf<MatOfDMatch>()
        matcher.knnMatch(profile.descriptors, photo.descriptors, knn, 2)
        val good = mutableListOf<DMatch>()
        for (pair in knn) {
            val m = pair.toArray()
            if (m.size == 2 && m[0].distance < profile.ratio * m[1].distance) good += m[0]
        }
        if (good.size < 8) return Match(null, good.size)

        val refPts = profile.keypoints.toArray()
        val photoPts = photo.keypoints.toArray()
        val src = MatOfPoint2f(*good.map { photoPts[it.trainIdx].pt }.toTypedArray<Point>())
        val dst = MatOfPoint2f(*good.map { refPts[it.queryIdx].pt }.toTypedArray<Point>())
        val inlierMask = Mat()
        val h = if (profile.similarityOnly) similarity(src, dst, inlierMask)
        else Calib3d.findHomography(src, dst, Calib3d.RANSAC, 5.0, inlierMask)
        val inliers = if (inlierMask.empty()) 0 else Core.countNonZero(inlierMask)
        if (h.empty() || inliers < profile.minInliers) return Match(null, inliers)
        // Second, independent check: the static labels must line up after warping. Rejects
        // lookalike screens (e.g. other Taiko versions sharing the same label text).
        val verify = verify(photoGray, profile, h)
        if (verify < profile.minVerify) return Match(null, inliers, verify)
        return Match(h, inliers, verify)
    }

    /** Rotation + scale + shift as a 3x3 homography (empty if it couldn't be fitted). */
    private fun similarity(src: MatOfPoint2f, dst: MatOfPoint2f, inliers: Mat): Mat {
        val affine = Calib3d.estimateAffinePartial2D(src, dst, inliers, Calib3d.RANSAC, 5.0)
        if (affine.empty()) return Mat()
        val h = Mat.eye(3, 3, CvType.CV_64F)
        affine.copyTo(h.rowRange(0, 2))
        return h
    }

    private fun verify(photoGray: Mat, profile: LocatorReference, homography: Mat): Double {
        val warped = Mat()
        Imgproc.warpPerspective(photoGray, warped, homography,
            Size(profile.referenceWidth.toDouble(), profile.referenceHeight.toDouble()))
        val a = Mat()
        val b = Mat()
        warped.submat(profile.verifyRect).convertTo(a, CvType.CV_32F)
        profile.reference.submat(profile.verifyRect).convertTo(b, CvType.CV_32F)
        val result = Mat()
        Imgproc.matchTemplate(a, b, result, Imgproc.TM_CCOEFF_NORMED)
        return result.get(0, 0)[0]
    }

    fun warp(photoRgba: Mat, profile: LocatorReference, homography: Mat): Mat {
        val out = Mat()
        Imgproc.warpPerspective(
            photoRgba, out, homography,
            Size(profile.referenceWidth.toDouble(), profile.referenceHeight.toDouble())
        )
        return out
    }
}
