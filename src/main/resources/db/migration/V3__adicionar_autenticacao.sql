-- Versão 2 do projeto: login com senha, perfil ADMIN e desativação de usuários.
-- As migrations V1 e V2 já aplicadas não são editadas; a mudança entra em uma nova versão.

ALTER TABLE usuarios ADD COLUMN senha VARCHAR(100);
ALTER TABLE usuarios ADD COLUMN ativo BOOLEAN NOT NULL DEFAULT TRUE;

-- Senha de demonstração "senha123" (hash BCrypt) para os usuários criados na V2.
UPDATE usuarios SET senha = '$2a$10$XnBedx9brQh5m6yA1OUjnOwoIyJRPcsrCsRTP.0T4jW1/FfcJYwGS';
ALTER TABLE usuarios ALTER COLUMN senha SET NOT NULL;

ALTER TABLE usuarios DROP CONSTRAINT usuarios_tipo_check;
ALTER TABLE usuarios ADD CONSTRAINT ck_usuario_tipo CHECK (tipo IN ('ADMIN', 'SOLICITANTE', 'TECNICO'));

ALTER TABLE usuarios DROP CONSTRAINT ck_usuario_setor;
ALTER TABLE usuarios ADD CONSTRAINT ck_usuario_setor CHECK (
    (tipo = 'TECNICO' AND setor_id IS NOT NULL)
    OR (tipo IN ('SOLICITANTE', 'ADMIN') AND setor_id IS NULL)
);
