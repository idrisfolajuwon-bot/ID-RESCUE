ALTER TABLE public.phone_recovery_guest_case_events
  ADD CONSTRAINT phone_recovery_guest_events_status_from_check
    CHECK (status_from IN ('submitted','under_review','more_information_needed','ownership_verified','closed')),
  ADD CONSTRAINT phone_recovery_guest_events_status_to_check
    CHECK (status_to IN ('submitted','under_review','more_information_needed','ownership_verified','closed')),
  ADD CONSTRAINT phone_recovery_guest_events_ownership_from_check
    CHECK (ownership_from IN ('unverified','verified','rejected')),
  ADD CONSTRAINT phone_recovery_guest_events_ownership_to_check
    CHECK (ownership_to IN ('unverified','verified','rejected'));

CREATE OR REPLACE FUNCTION public.apply_phone_recovery_guest_review(
  p_case_reference text,
  p_actor_id uuid,
  p_decision text,
  p_evidence_type text DEFAULT NULL,
  p_evidence_checked boolean DEFAULT false
)
RETURNS TABLE(case_reference text, status text, ownership_status text, updated_at timestamptz)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_case public.phone_recovery_guest_cases%ROWTYPE;
  v_status text;
  v_ownership text;
  v_event text;
  v_message text;
BEGIN
  IF p_case_reference IS NULL OR p_case_reference !~ '^IDF-G-[A-F0-9]{12}$'
     OR p_actor_id IS NULL
     OR p_decision IS NULL
     OR p_decision NOT IN ('start_review','request_information','verify_ownership','reject_ownership','close') THEN
    RAISE EXCEPTION 'INVALID_REVIEW_REQUEST' USING ERRCODE = '22023';
  END IF;

  SELECT * INTO v_case
  FROM public.phone_recovery_guest_cases
  WHERE phone_recovery_guest_cases.case_reference = p_case_reference
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'GUEST_CASE_NOT_FOUND' USING ERRCODE = 'P0002';
  END IF;

  v_status := v_case.status;
  v_ownership := v_case.ownership_status;

  CASE p_decision
    WHEN 'start_review' THEN
      IF v_case.status NOT IN ('submitted','more_information_needed') THEN
        RAISE EXCEPTION 'INVALID_STATUS_TRANSITION' USING ERRCODE = '22023';
      END IF;
      v_status := 'under_review';
      v_event := 'review_started';
      v_message := 'A reviewer has started a staging review. No phone location was requested or generated.';

    WHEN 'request_information' THEN
      IF v_case.status NOT IN ('submitted','under_review') THEN
        RAISE EXCEPTION 'INVALID_STATUS_TRANSITION' USING ERRCODE = '22023';
      END IF;
      v_status := 'more_information_needed';
      v_event := 'information_requested';
      v_message := 'More ownership information is required before this staging review can continue. No notification was sent.';

    WHEN 'verify_ownership' THEN
      IF v_case.status <> 'under_review' OR v_case.ownership_status <> 'unverified'
         OR p_evidence_checked IS DISTINCT FROM true
         OR p_evidence_type IS NULL
         OR p_evidence_type NOT IN ('purchase_receipt','carrier_account_record','manufacturer_record','official_report','other_authorized_record') THEN
        RAISE EXCEPTION 'OWNERSHIP_EVIDENCE_REQUIRED' USING ERRCODE = '22023';
      END IF;
      v_status := 'ownership_verified';
      v_ownership := 'verified';
      v_event := 'ownership_verified';
      v_message := 'Ownership was marked verified in this staging review. This does not locate the phone.';

    WHEN 'reject_ownership' THEN
      IF v_case.status <> 'under_review' OR v_case.ownership_status <> 'unverified'
         OR p_evidence_checked IS DISTINCT FROM true
         OR p_evidence_type IS NULL
         OR p_evidence_type NOT IN ('purchase_receipt','carrier_account_record','manufacturer_record','official_report','other_authorized_record') THEN
        RAISE EXCEPTION 'OWNERSHIP_EVIDENCE_REQUIRED' USING ERRCODE = '22023';
      END IF;
      v_status := 'closed';
      v_ownership := 'rejected';
      v_event := 'ownership_rejected';
      v_message := 'Ownership could not be verified in this staging review. This does not indicate phone location.';

    WHEN 'close' THEN
      IF v_case.status = 'closed' THEN
        RAISE EXCEPTION 'CASE_ALREADY_CLOSED' USING ERRCODE = '22023';
      END IF;
      v_status := 'closed';
      v_event := 'closed';
      v_message := 'This staging case was closed by an authorised reviewer. No location lookup was performed.';
  END CASE;

  UPDATE public.phone_recovery_guest_cases
  SET status = v_status,
      ownership_status = v_ownership,
      updated_at = now()
  WHERE id = v_case.id;

  INSERT INTO public.phone_recovery_guest_case_events (
    case_id, actor_id, actor_role, event_type,
    status_from, status_to, ownership_from, ownership_to,
    evidence_type, public_message
  ) VALUES (
    v_case.id, p_actor_id, 'reviewer', v_event,
    v_case.status, v_status, v_case.ownership_status, v_ownership,
    CASE WHEN p_decision IN ('verify_ownership','reject_ownership') THEN p_evidence_type ELSE NULL END,
    v_message
  );

  RETURN QUERY
  SELECT v_case.case_reference, v_status, v_ownership, now();
END;
$$;

REVOKE ALL ON FUNCTION public.apply_phone_recovery_guest_review(text,uuid,text,text,boolean) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.apply_phone_recovery_guest_review(text,uuid,text,text,boolean) TO service_role;
