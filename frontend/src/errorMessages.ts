/**
 * Translates the messages the backend sends (English, RFC 7807) into Portuguese for display.
 * Presentation only: the API contract and the backend are untouched. Unknown text is shown as received
 * (e.g. rejection reasons that already come from the Central in Portuguese).
 */

const TITLES: Record<string, string> = {
  'Beneficiary not authorized': 'Beneficiário não autorizado',
  'Idempotency key reused': 'Solicitação já utilizada',
  'Installments not eligible': 'Parcelas não elegíveis',
  'Portability outcome uncertain': 'Resultado da portabilidade incerto',
  'Portability not submitted': 'Portabilidade não enviada',
  'Operation not found': 'Operação não encontrada',
  'Central unavailable': 'Central indisponível',
  'Central integration error': 'Erro de integração com a Central',
  'Unexpected error': 'Erro inesperado',
  'Invalid request': 'Solicitação inválida',
  'Connection error': 'Erro de conexão',
  'Request failed': 'Falha na solicitação',
}

const EXACT: Record<string, string> = {
  'The Central de Convênios is unavailable at the moment. Please try again in a few moments.':
    'A Central de Convênios está indisponível no momento. Tente novamente em instantes.',
  'The Central de Convênios returned an unexpected response.':
    'A Central de Convênios retornou uma resposta inesperada.',
  'Something went wrong on our side. Please try again; if it persists, contact support.':
    'Algo deu errado do nosso lado. Tente novamente; se persistir, entre em contato com o suporte.',
  'Could not reach the server. Check that the backend is running.':
    'Não foi possível conectar ao servidor. Verifique se o serviço está em execução.',
  'This Idempotency-Key was already used for a different portability request. Generate a new key for a new request.':
    'Esta solicitação já foi utilizada com dados diferentes. Inicie uma nova solicitação.',
  // Failure reasons stored on the operation
  'The Central de Convênios was unavailable and did not accept the request. No portability was registered.':
    'A Central de Convênios estava indisponível e não aceitou a solicitação. Nenhuma portabilidade foi registrada.',
  'The Central de Convênios did not answer the request (timeout or lost connection). It may or may not have been registered there.':
    'A Central de Convênios não respondeu à solicitação (tempo esgotado ou conexão perdida). Ela pode ou não ter sido registrada lá.',
  'The Central de Convênios returned an unexpected response. The result of the request is uncertain.':
    'A Central de Convênios retornou uma resposta inesperada. O resultado da solicitação é incerto.',
  'The Central de Convênios no longer recognizes the protocol of this operation, so its outcome is unknown. The installments stay reserved; confirm the result with the Central.':
    'A Central de Convênios não reconhece mais o protocolo desta operação, então o resultado é desconhecido. As parcelas permanecem reservadas; confirme o resultado com a Central.',
  // Validation messages
  'beneficiaryId is required': 'Informe o ID do beneficiário',
  "beneficiaryId must have up to 50 letters, digits, '_' or '-'":
    "O ID do beneficiário deve ter até 50 letras, dígitos, '_' ou '-'",
  "must have up to 50 letters, digits, '_' or '-'": "O ID deve ter até 50 letras, dígitos, '_' ou '-'",
  'select at least one installment': 'Selecione ao menos uma parcela',
  'at most 50 installments per request': 'No máximo 50 parcelas por solicitação',
  'installment ids cannot be blank': 'Os IDs das parcelas não podem ficar em branco',
  'installment ids have at most 50 characters': 'Os IDs das parcelas têm no máximo 50 caracteres',
  'destinationAccount is required': 'Informe a conta de destino',
  'bankCode is required': 'Informe o código do banco',
  'bankCode must have 3 digits': 'O código do banco deve ter 3 dígitos',
  'branch is required': 'Informe a agência',
  'branch must have 4 digits': 'A agência deve ter 4 dígitos',
  'accountNumber is required': 'Informe o número da conta',
  'accountNumber must have up to 12 digits and an optional check digit (e.g. 12345-6)':
    'O número da conta deve ter até 12 dígitos e um dígito verificador opcional (ex.: 12345-6)',
}

const PATTERNS: [RegExp, (match: RegExpMatchArray) => string][] = [
  [
    /^Beneficiary (.+) has not authorized the platform yet$/,
    (m) => `O beneficiário ${m[1]} ainda não autorizou a plataforma. Registre a autorização para continuar.`,
  ],
  [
    /^Installments not eligible for portability: (.+)\. They may not belong to the beneficiary, not be open, or already be in another operation\.$/,
    (m) =>
      `As parcelas ${m[1]} não estão elegíveis para portabilidade. Elas podem não pertencer ao beneficiário, não estar abertas ou já estar em outra operação.`,
  ],
  [/^Portability operation (.+) was not found$/, (m) => `A operação de portabilidade ${m[1]} não foi encontrada.`],
  [/^The server answered with status (\d+)\.$/, (m) => `O servidor respondeu com o status ${m[1]}.`],
]

export function translateTitle(title: string): string {
  return TITLES[title] ?? title
}

function translateOne(text: string): string {
  const exact = EXACT[text]
  if (exact) return exact
  for (const [pattern, build] of PATTERNS) {
    const match = text.match(pattern)
    if (match) return build(match)
  }
  return text
}

/** Validation errors arrive joined by "; ", so each part is translated on its own. */
export function translateMessage(message: string): string {
  const whole = translateOne(message)
  if (whole !== message) return whole
  return message.split('; ').map(translateOne).join('; ')
}
