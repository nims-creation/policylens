INSERT INTO policy_versions (
    insurer_name,
    product_name,
    version_reference,
    document_key
)
VALUES (
    'PolicyLens Demo Insurance',
    'Hospital Reimbursement Demo',
    'DEMO-V1',
    'policies/demo/hospital-reimbursement/v1/wording.pdf'
)
ON CONFLICT (insurer_name, product_name, version_reference)
DO NOTHING;

SELECT id, insurer_name, product_name, version_reference
FROM policy_versions
WHERE insurer_name = 'PolicyLens Demo Insurance'
  AND product_name = 'Hospital Reimbursement Demo'
  AND version_reference = 'DEMO-V1';