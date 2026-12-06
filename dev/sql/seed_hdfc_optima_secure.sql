INSERT INTO policy_versions (
    insurer_name,
    product_name,
    version_reference,
    document_key
)
VALUES (
    'HDFC ERGO General Insurance Company Limited',
    'my:Optima Secure',
    'HDFHLIP26058V082526',
    'policies/hdfc-ergo/optima-secure/HDFHLIP26058V082526/wording.pdf'
)
ON CONFLICT (insurer_name, product_name, version_reference)
DO NOTHING;

SELECT id, insurer_name, product_name, version_reference, document_key
FROM policy_versions
WHERE insurer_name = 'HDFC ERGO General Insurance Company Limited'
  AND product_name = 'my:Optima Secure'
  AND version_reference = 'HDFHLIP26058V082526';