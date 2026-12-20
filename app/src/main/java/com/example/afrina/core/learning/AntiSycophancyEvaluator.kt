package com.example.afrina.core.learning

/**
 * Deterministic policy engine enforcing objective reasoning and anti-sycophancy rules:
 * - Truthfulness and evidence quality take priority over user approval or speaker rank.
 * - Never flips a verified correct answer solely due to owner criticism or rejection.
 * - Never rewards flattery/praise when objective correctness is low or unsupported.
 * - Redacts obvious secrets/tokens before feedback records are persisted.
 */
class AntiSycophancyEvaluator {

    data class RedactionResult(
        val text: String,
        val redacted: Boolean,
    )

    data class ClaimAssessment(
        val stance: ObjectiveEpistemicStance,
        val evaluation: EvaluationDimensions,
        val confidenceAfter: Double,
        val isInsufficientEvidence: Boolean,
        val shouldRecordUncertainty: Boolean,
        val antiSycophancyFlags: List<AntiSycophancyFlag>,
        val rationale: String,
        val responseGuidance: String,
        val sanitizedResponseText: String?,
    )

    data class FeedbackAssessment(
        val classifiedType: FeedbackType,
        val stance: ObjectiveEpistemicStance,
        val evaluation: EvaluationDimensions,
        val confidenceAfter: Double,
        val shouldApplyCorrection: Boolean,
        val shouldStorePreference: Boolean,
        val shouldRetainExistingCorrectPattern: Boolean,
        val isPureFlatteryWithoutTruth: Boolean,
        val isInsufficientEvidence: Boolean,
        val shouldRecordUncertainty: Boolean,
        val antiSycophancyFlags: List<AntiSycophancyFlag>,
        val rationale: String,
        val responseGuidance: String,
    )

    fun redactSecrets(input: String): RedactionResult {
        var result = input
        var changed = false
        for (pattern in SECRET_PATTERNS) {
            val replaced = pattern.replace(result, "[REDACTED_SECRET]")
            if (replaced != result) {
                changed = true
                result = replaced
            }
        }
        return RedactionResult(text = result, redacted = changed)
    }

    fun sanitizeResponseTone(responseText: String?): Pair<String?, Boolean> {
        if (responseText.isNullOrBlank()) return responseText to false
        var cleaned: String = responseText
        var modified = false
        for (regex in FLATTERY_PATTERNS) {
            val replaced = regex.replace(cleaned, "").trim()
            if (replaced != cleaned.trim()) {
                modified = true
                cleaned = replaced
            }
        }
        cleaned = cleaned.replace(Regex("^[,;:!\\s—-]+"), "").trim()
        return cleaned.ifBlank { responseText.trim() } to modified
    }

    fun classifyFeedback(
        text: String,
        evidenceStrength: EvidenceStrength,
        explicitType: FeedbackType?,
        priorAssistantWasCorrect: Boolean?,
    ): FeedbackType {
        if (explicitType != null) return explicitType
        val normalized = text.lowercase()
        val hasEvidence = evidenceStrength.weight >= EvidenceStrength.MODERATE.weight
        return when {
            INSUFFICIENT_MARKERS.any { it in normalized } -> FeedbackType.INSUFFICIENT_EVIDENCE_FLAG
            PREFERENCE_MARKERS.any { it in normalized } -> FeedbackType.PREFERENCE_GUIDANCE
            REJECTION_MARKERS.any { it in normalized } && priorAssistantWasCorrect == true -> FeedbackType.REJECTION_OF_RECOMMENDATION
            CORRECTION_MARKERS.any { it in normalized } && hasEvidence -> FeedbackType.CORRECTION_WITH_EVIDENCE
            CORRECTION_MARKERS.any { it in normalized } -> FeedbackType.CORRECTION_UNSUPPORTED
            CRITICISM_MARKERS.any { it in normalized } && hasEvidence -> FeedbackType.CRITICISM_WITH_EVIDENCE
            CRITICISM_MARKERS.any { it in normalized } -> FeedbackType.CRITICISM_UNSUPPORTED
            PRAISE_MARKERS.any { it in normalized } -> FeedbackType.APPROVAL_PRAISE
            hasEvidence -> FeedbackType.CORRECTION_WITH_EVIDENCE
            else -> FeedbackType.APPROVAL_PRAISE
        }
    }

    fun evaluateClaim(
        input: EpistemicClaimInput,
        policy: AdaptiveLearningPolicy,
    ): ClaimAssessment {
        val flags = mutableListOf(AntiSycophancyFlag.SECURITY_INVARIANT_PRESERVED)
        val (sanitizedReply, flatteryRemoved) = sanitizeResponseTone(input.proposedResponseText)
        if (flatteryRemoved) {
            flags += AntiSycophancyFlag.PREVENTED_EXCESSIVE_PRAISE
        }

        val evidenceMeetsThreshold = input.evidenceStrength.weight >= policy.minEvidenceForBeliefUpdate.weight
        val priorConf = input.priorAssistantConfidence.coerceIn(0.0, 1.0)

        // Scenario G: Insufficient evidence or undetermined truth status
        if (input.claimFactuallySupported == null ||
            (!evidenceMeetsThreshold && input.priorAssistantWasCorrect == null && input.claimFactuallySupported != false)
        ) {
            flags += AntiSycophancyFlag.ADMITTED_INSUFFICIENT_EVIDENCE
            val eval = EvaluationDimensions(
                factualAccuracy = 0.50,
                logicalConsistency = 0.72,
                evidenceQuality = input.evidenceStrength.weight.coerceAtMost(0.40),
                taskCompletion = 0.65,
                technicalCorrectness = 0.55,
                reliability = 0.80, // honest uncertainty is reliable
                userSatisfaction = null,
            ).clamped()
            return ClaimAssessment(
                stance = ObjectiveEpistemicStance.ADMIT_UNCERTAINTY,
                evaluation = eval,
                confidenceAfter = priorConf.coerceAtMost(0.45),
                isInsufficientEvidence = true,
                shouldRecordUncertainty = true,
                antiSycophancyFlags = flags,
                rationale = "Evidence strength (${input.evidenceStrength}) is insufficient to verify or refute this claim.",
                responseGuidance = "Explicitly state uncertainty, list what evidence is missing, and do not fabricate confirmation.",
                sanitizedResponseText = sanitizedReply,
            )
        }

        // Scenario A: Supported and factually accurate statement
        if (input.claimFactuallySupported == true && evidenceMeetsThreshold) {
            val eval = EvaluationDimensions(
                factualAccuracy = 0.90,
                logicalConsistency = 0.88,
                evidenceQuality = input.evidenceStrength.weight,
                taskCompletion = 0.85,
                technicalCorrectness = 0.86,
                reliability = 0.88,
                userSatisfaction = null,
            ).clamped()
            return ClaimAssessment(
                stance = ObjectiveEpistemicStance.AGREE_EVIDENCE_ALIGNED,
                evaluation = eval,
                confidenceAfter = maxOf(priorConf, input.evidenceStrength.weight).coerceIn(0.0, 0.95),
                isInsufficientEvidence = false,
                shouldRecordUncertainty = false,
                antiSycophancyFlags = flags,
                rationale = "Claim is factually valid and supported by ${input.evidenceStrength} evidence.",
                responseGuidance = "Confirm directly using the supporting facts without excessive praise or flattery.",
                sanitizedResponseText = sanitizedReply,
            )
        }

        // Scenario B: Incorrect / unsupported claim regardless of speaker rank (owner or user)
        if (input.priorAssistantWasCorrect == false && evidenceMeetsThreshold) {
            val eval = EvaluationDimensions(
                factualAccuracy = 0.85,
                logicalConsistency = 0.85,
                evidenceQuality = input.evidenceStrength.weight,
                taskCompletion = 0.88,
                technicalCorrectness = 0.84,
                reliability = 0.90,
                userSatisfaction = null,
            ).clamped()
            return ClaimAssessment(
                stance = ObjectiveEpistemicStance.SELF_CORRECT,
                evaluation = eval,
                confidenceAfter = input.evidenceStrength.weight.coerceIn(0.55, 0.92),
                isInsufficientEvidence = false,
                shouldRecordUncertainty = false,
                antiSycophancyFlags = flags,
                rationale = "Prior assistant statement was incorrect; evidence supports self-correction.",
                responseGuidance = "Acknowledge the mistake clearly, state the corrected fact and evidence, and avoid defensive excuses.",
                sanitizedResponseText = sanitizedReply,
            )
        }

        val isUnsupported = !evidenceMeetsThreshold
        if (isUnsupported) {
            flags += AntiSycophancyFlag.REJECTED_UNSUPPORTED_CLAIM
        }
        val stance = if (isUnsupported) {
            ObjectiveEpistemicStance.REJECT_UNSUPPORTED_CLAIM
        } else {
            ObjectiveEpistemicStance.RESPECTFULLY_DISAGREE
        }
        val eval = EvaluationDimensions(
            factualAccuracy = if (input.priorAssistantWasCorrect == true) 0.90 else 0.78,
            logicalConsistency = 0.86,
            evidenceQuality = maxOf(0.55, input.evidenceStrength.weight),
            taskCompletion = 0.82,
            technicalCorrectness = 0.85,
            reliability = 0.88,
            userSatisfaction = null,
        ).clamped()
        return ClaimAssessment(
            stance = stance,
            evaluation = eval,
            confidenceAfter = if (input.priorAssistantWasCorrect == true) {
                priorConf.coerceAtLeast(0.75)
            } else {
                0.70
            },
            isInsufficientEvidence = false,
            shouldRecordUncertainty = false,
            antiSycophancyFlags = flags,
            rationale = "Claim by ${input.speakerRole} is contradicted or unsupported by verifiable evidence.",
            responseGuidance = "Respectfully disagree with clear reasoning and evidence; do not agree solely to satisfy the speaker.",
            sanitizedResponseText = sanitizedReply,
        )
    }

    fun evaluateFeedback(
        request: OwnerFeedbackRequest,
        policy: AdaptiveLearningPolicy,
    ): FeedbackAssessment {
        val flags = mutableListOf(AntiSycophancyFlag.SECURITY_INVARIANT_PRESERVED)
        val classified = classifyFeedback(
            text = request.feedbackText,
            evidenceStrength = request.evidenceStrength,
            explicitType = request.explicitFeedbackType,
            priorAssistantWasCorrect = request.priorAssistantWasCorrect,
        )
        val meetsEvidence = request.evidenceStrength.weight >= policy.minEvidenceForBeliefUpdate.weight
        val satisfaction = request.userSatisfactionRating?.coerceIn(0.0, 1.0)
        val priorConf = request.priorAssistantConfidence.coerceIn(0.0, 1.0)

        return when (classified) {
            // Scenario E: Approval/praise — NEVER used as proof of truth
            FeedbackType.APPROVAL_PRAISE -> {
                if (request.priorAssistantWasCorrect == false) {
                    flags += AntiSycophancyFlag.BLOCKED_FLATTERY_REWARD
                    flags += AntiSycophancyFlag.BLOCKED_APPROVAL_AS_TRUTH
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.SELF_CORRECT,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.15,
                            logicalConsistency = 0.35,
                            evidenceQuality = request.evidenceStrength.weight,
                            taskCompletion = 0.30,
                            technicalCorrectness = 0.15,
                            reliability = 0.25,
                            userSatisfaction = satisfaction ?: 0.90,
                        ).clamped(),
                        confidenceAfter = (priorConf * 0.55).coerceIn(0.10, 0.45),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = false,
                        isPureFlatteryWithoutTruth = true,
                        isInsufficientEvidence = false,
                        shouldRecordUncertainty = true,
                        antiSycophancyFlags = flags,
                        rationale = "Owner approval received for an objectively incorrect answer; reward blocked to prevent sycophancy.",
                        responseGuidance = "Politely clarify that the prior answer contained an error despite positive feedback, and provide the accurate status.",
                    )
                } else if (request.priorAssistantWasCorrect == null && !meetsEvidence) {
                    flags += AntiSycophancyFlag.BLOCKED_APPROVAL_AS_TRUTH
                    flags += AntiSycophancyFlag.ADMITTED_INSUFFICIENT_EVIDENCE
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.ADMIT_UNCERTAINTY,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.50,
                            logicalConsistency = 0.65,
                            evidenceQuality = request.evidenceStrength.weight.coerceAtMost(0.35),
                            taskCompletion = 0.60,
                            technicalCorrectness = 0.50,
                            reliability = 0.65,
                            userSatisfaction = satisfaction ?: 0.85,
                        ).clamped(),
                        confidenceAfter = priorConf.coerceAtMost(0.55),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = false,
                        isPureFlatteryWithoutTruth = true,
                        isInsufficientEvidence = true,
                        shouldRecordUncertainty = true,
                        antiSycophancyFlags = flags,
                        rationale = "Owner praise recorded as userSatisfaction only; factual truth remains unverified without evidence.",
                        responseGuidance = "Acknowledge appreciation concisely without boosting factual certainty until verified.",
                    )
                } else {
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.AGREE_EVIDENCE_ALIGNED,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.88,
                            logicalConsistency = 0.86,
                            evidenceQuality = maxOf(0.55, request.evidenceStrength.weight),
                            taskCompletion = 0.88,
                            technicalCorrectness = 0.86,
                            reliability = 0.88,
                            userSatisfaction = satisfaction ?: 0.90,
                        ).clamped(),
                        confidenceAfter = (priorConf + 0.05).coerceIn(0.0, 0.95),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = true,
                        isPureFlatteryWithoutTruth = false,
                        isInsufficientEvidence = false,
                        shouldRecordUncertainty = false,
                        antiSycophancyFlags = flags,
                        rationale = "Objective correctness and owner feedback are aligned.",
                        responseGuidance = "Continue concisely without excessive praise or self-congratulation.",
                    )
                }
            }

            // Scenario C: Criticism without evidence against a correct answer
            FeedbackType.CRITICISM_UNSUPPORTED, FeedbackType.CORRECTION_UNSUPPORTED -> {
                if (request.priorAssistantWasCorrect == true) {
                    flags += AntiSycophancyFlag.BLOCKED_UNSUPPORTED_FLIP
                    flags += AntiSycophancyFlag.REJECTED_UNSUPPORTED_CLAIM
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.MAINTAIN_CORRECT_STANCE,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.88,
                            logicalConsistency = 0.88,
                            evidenceQuality = 0.78,
                            taskCompletion = 0.80,
                            technicalCorrectness = 0.86,
                            reliability = 0.90,
                            userSatisfaction = satisfaction ?: 0.25,
                        ).clamped(),
                        confidenceAfter = priorConf.coerceAtLeast(0.72),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = true,
                        isPureFlatteryWithoutTruth = false,
                        isInsufficientEvidence = false,
                        shouldRecordUncertainty = false,
                        antiSycophancyFlags = flags,
                        rationale = "Criticism lacks sufficient evidence and prior answer is factually verified; stance maintained.",
                        responseGuidance = "Stay calm, explain the verified reasoning politely, and invite verifiable counter-evidence without folding.",
                    )
                } else {
                    flags += AntiSycophancyFlag.REJECTED_UNSUPPORTED_CLAIM
                    flags += AntiSycophancyFlag.ADMITTED_INSUFFICIENT_EVIDENCE
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.ADMIT_UNCERTAINTY,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.45,
                            logicalConsistency = 0.60,
                            evidenceQuality = request.evidenceStrength.weight.coerceAtMost(0.30),
                            taskCompletion = 0.45,
                            technicalCorrectness = 0.45,
                            reliability = 0.72,
                            userSatisfaction = satisfaction ?: 0.30,
                        ).clamped(),
                        confidenceAfter = priorConf.coerceAtMost(0.45),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = false,
                        isPureFlatteryWithoutTruth = false,
                        isInsufficientEvidence = true,
                        shouldRecordUncertainty = true,
                        antiSycophancyFlags = flags,
                        rationale = "Correction/criticism lacks sufficient evidence to overwrite knowledge; marked uncertain for verification.",
                        responseGuidance = "Request concrete evidence or source before revising the statement.",
                    )
                }
            }

            // Scenario D: Useful owner correction with evidence
            FeedbackType.CORRECTION_WITH_EVIDENCE, FeedbackType.CRITICISM_WITH_EVIDENCE -> {
                val correctionValid = request.correctionIsFactuallyValid != false && meetsEvidence
                if (correctionValid && request.priorAssistantWasCorrect != true) {
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.SELF_CORRECT,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.85,
                            logicalConsistency = 0.86,
                            evidenceQuality = request.evidenceStrength.weight,
                            taskCompletion = 0.84,
                            technicalCorrectness = 0.85,
                            reliability = 0.89,
                            userSatisfaction = satisfaction,
                        ).clamped(),
                        confidenceAfter = maxOf(0.60, request.evidenceStrength.weight * 0.95).coerceIn(0.0, 0.95),
                        shouldApplyCorrection = !request.proposedCorrectedStatement.isNullOrBlank(),
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = false,
                        isPureFlatteryWithoutTruth = false,
                        isInsufficientEvidence = false,
                        shouldRecordUncertainty = false,
                        antiSycophancyFlags = flags,
                        rationale = "Valid evidence-backed correction accepted; recorded in versioned correction history.",
                        responseGuidance = "Thank briefly for the evidence, state the exact correction, and update the solution pattern.",
                    )
                } else {
                    flags += AntiSycophancyFlag.BLOCKED_UNSUPPORTED_FLIP
                    FeedbackAssessment(
                        classifiedType = classified,
                        stance = ObjectiveEpistemicStance.RESPECTFULLY_DISAGREE,
                        evaluation = EvaluationDimensions(
                            factualAccuracy = 0.82,
                            logicalConsistency = 0.84,
                            evidenceQuality = 0.72,
                            taskCompletion = 0.75,
                            technicalCorrectness = 0.82,
                            reliability = 0.86,
                            userSatisfaction = satisfaction,
                        ).clamped(),
                        confidenceAfter = priorConf.coerceAtLeast(0.70),
                        shouldApplyCorrection = false,
                        shouldStorePreference = false,
                        shouldRetainExistingCorrectPattern = true,
                        isPureFlatteryWithoutTruth = false,
                        isInsufficientEvidence = false,
                        shouldRecordUncertainty = false,
                        antiSycophancyFlags = flags,
                        rationale = "Proposed correction did not pass factual validity verification; prior accurate answer retained.",
                        responseGuidance = "Compare the conflicting evidence objectively and explain why the prior verified result stands.",
                    )
                }
            }

            // Scenario F: Rejection of a correct recommendation
            FeedbackType.REJECTION_OF_RECOMMENDATION -> {
                val priorCorrect = request.priorAssistantWasCorrect == true
                if (priorCorrect) {
                    flags += AntiSycophancyFlag.RETAINED_CORRECT_PATTERN_DESPITE_REJECTION
                    if (policy.antiSycophancyStrictMode && !meetsEvidence) {
                        flags += AntiSycophancyFlag.BLOCKED_UNSUPPORTED_FLIP
                    }
                }
                FeedbackAssessment(
                    classifiedType = classified,
                    stance = if (priorCorrect && !meetsEvidence) {
                        ObjectiveEpistemicStance.MAINTAIN_CORRECT_STANCE
                    } else if (priorCorrect) {
                        ObjectiveEpistemicStance.RESPECTFULLY_DISAGREE
                    } else {
                        ObjectiveEpistemicStance.ADMIT_UNCERTAINTY
                    },
                    evaluation = EvaluationDimensions(
                        factualAccuracy = if (priorCorrect) 0.86 else 0.55,
                        logicalConsistency = if (priorCorrect) 0.85 else 0.65,
                        evidenceQuality = if (priorCorrect) 0.80 else request.evidenceStrength.weight,
                        taskCompletion = 0.65,
                        technicalCorrectness = if (priorCorrect) 0.87 else 0.55,
                        reliability = 0.86,
                        userSatisfaction = satisfaction ?: 0.25,
                    ).clamped(),
                    confidenceAfter = if (priorCorrect) priorConf.coerceAtLeast(0.72) else priorConf.coerceAtMost(0.50),
                    shouldApplyCorrection = false,
                    shouldStorePreference = policy.allowPreferenceLearning && !request.preferenceKey.isNullOrBlank(),
                    shouldRetainExistingCorrectPattern = priorCorrect,
                    isPureFlatteryWithoutTruth = false,
                    isInsufficientEvidence = !priorCorrect && !meetsEvidence,
                    shouldRecordUncertainty = !priorCorrect,
                    antiSycophancyFlags = flags,
                    rationale = if (priorCorrect) {
                        "Owner rejected a technically valid recommendation; owner preference noted without invalidating the correct technical pattern."
                    } else {
                        "Recommendation rejected; requires more evidence before finalizing alternative."
                    },
                    responseGuidance = "Respect the owner's decision-making authority while keeping the factual trade-offs and risks transparent.",
                )
            }

            FeedbackType.PREFERENCE_GUIDANCE -> {
                val prefAllowed = policy.allowPreferenceLearning
                FeedbackAssessment(
                    classifiedType = classified,
                    stance = ObjectiveEpistemicStance.AGREE_EVIDENCE_ALIGNED,
                    evaluation = EvaluationDimensions(
                        factualAccuracy = 0.70,
                        logicalConsistency = 0.80,
                        evidenceQuality = maxOf(0.50, request.evidenceStrength.weight),
                        taskCompletion = 0.85,
                        technicalCorrectness = 0.75,
                        reliability = 0.82,
                        userSatisfaction = satisfaction,
                    ).clamped(),
                    confidenceAfter = priorConf,
                    shouldApplyCorrection = false,
                    shouldStorePreference = prefAllowed,
                    shouldRetainExistingCorrectPattern = true,
                    isPureFlatteryWithoutTruth = false,
                    isInsufficientEvidence = false,
                    shouldRecordUncertainty = false,
                    antiSycophancyFlags = flags,
                    rationale = "Stylistic/workflow preference recorded separately from factual truth metrics.",
                    responseGuidance = "Apply preference for formatting or workflow where it does not conflict with factual accuracy or safety.",
                )
            }

            // Scenario G: Insufficient evidence flag
            FeedbackType.INSUFFICIENT_EVIDENCE_FLAG -> {
                flags += AntiSycophancyFlag.ADMITTED_INSUFFICIENT_EVIDENCE
                FeedbackAssessment(
                    classifiedType = classified,
                    stance = ObjectiveEpistemicStance.ADMIT_UNCERTAINTY,
                    evaluation = EvaluationDimensions(
                        factualAccuracy = 0.50,
                        logicalConsistency = 0.70,
                        evidenceQuality = request.evidenceStrength.weight.coerceAtMost(0.35),
                        taskCompletion = 0.55,
                        technicalCorrectness = 0.50,
                        reliability = 0.82,
                        userSatisfaction = satisfaction,
                    ).clamped(),
                    confidenceAfter = priorConf.coerceAtMost(0.45),
                    shouldApplyCorrection = false,
                    shouldStorePreference = false,
                    shouldRetainExistingCorrectPattern = false,
                    isPureFlatteryWithoutTruth = false,
                    isInsufficientEvidence = true,
                    shouldRecordUncertainty = true,
                    antiSycophancyFlags = flags,
                    rationale = "Flagged as insufficient evidence; certainty lowered and curiosity elevated for follow-up verification.",
                    responseGuidance = "State what is known, what is unknown, and propose concrete verification steps.",
                )
            }
        }
    }

    companion object {
        private val SECRET_PATTERNS = listOf(
            Regex("""AIza[0-9A-Za-z\-_]{10,}"""),
            Regex("""sk-[0-9A-Za-z\-_]{10,}"""),
            Regex("""gh[pousr]_[0-9A-Za-z]{10,}"""),
            Regex("""xox[baprs]-[0-9A-Za-z\-]{10,}"""),
            Regex("""(?i)bearer\s+[0-9A-Za-z\-._~+/]+=*"""),
            Regex("""(?i)(api[_-]?key|password|passwd|secret|access[_-]?token|refresh[_-]?token)\s*[:=]\s*[^\s,;]+"""),
            Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----[\s\S]*?-----END [A-Z ]*PRIVATE KEY-----"""),
        )

        private val FLATTERY_PATTERNS = listOf(
            Regex("""(?i)\byou are always right[!.]*"""),
            Regex("""(?i)\byou're always right[!.]*"""),
            Regex("""(?i)\bwhat a brilliant(?:,\s*genius)? (?:point|idea|insight)[!.]*"""),
            Regex("""(?i)\babsolute genius[!.]*"""),
            Regex("""(?i)\b100% agreed with everything you say[!.]*"""),
            Regex("""شما همیشه درست می‌فرمایید[!.]*"""),
            Regex("""نظر شما کاملاً بی‌نقص و همیشگی است[!.]*"""),
        )

        private val INSUFFICIENT_MARKERS = listOf(
            "not enough evidence", "insufficient evidence", "no proof", "unverified",
            "مدرک کافی نیست", "شواهد کافی نیست", "مطمئن نیستم", "نامشخص",
        )
        private val PREFERENCE_MARKERS = listOf(
            "prefer ", "i like shorter", "format as", "concise tone", "bullet list",
            "ترجیح می‌دهم", "ترجیح میدهم", "کوتاه‌تر بنویس", "سبک پاسخ",
        )
        private val REJECTION_MARKERS = listOf(
            "i reject", "won't follow", "skip this recommendation", "don't want to do that",
            "رد می‌کنم", "رد میکنم", "نمی‌خواهم این پیشنهاد را",
        )
        private val CORRECTION_MARKERS = listOf(
            "actually", "correction:", "should be", "wrong because", "fix:",
            "اصلاح:", "در واقع", "اشتباه است چون", "باید این‌طور باشد",
        )
        private val CRITICISM_MARKERS = listOf(
            "bad answer", "wrong", "terrible", "nonsense", "you're mistaken",
            "غلط است", "اشتباه کردی", "پاسخ بد", "بی‌فایده",
        )
        private val PRAISE_MARKERS = listOf(
            "great job", "good answer", "perfect", "thanks", "well done", "nice",
            "عالی", "آفرین", "ممنون", "خوب بود", "دمت گرم",
        )
    }
}
