-- After preparing the PDF, register it without starting full ingestion or enabling new claims.
INSERT INTO policy_versions (insurer_name, product_name, version_reference, document_key, active)
VALUES (
    'Star Health and Allied Insurance Company Limited',
    'Star Comprehensive Insurance Policy',
    'SHAHLIP26044V092526',
    'policies/star-health/comprehensive/SHAHLIP26044V092526/wording.pdf',
    false
)
ON CONFLICT (insurer_name, product_name, version_reference) DO NOTHING;

SELECT id, version_reference, document_key, active
FROM policy_versions
WHERE insurer_name = 'Star Health and Allied Insurance Company Limited'
  AND product_name = 'Star Comprehensive Insurance Policy'
  AND version_reference = 'SHAHLIP26044V092526';
