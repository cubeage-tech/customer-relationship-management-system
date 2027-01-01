import { changeLeadStage } from '../services/lead.service';
import { askOverrideReason, isStageSkip } from './stageOverride';

const isDuplicateCustomer = (error) => error?.response?.data?.errorCode === 'DUPLICATE_CUSTOMER';

/**
 * Moves a lead to a stage, asking the user whenever the server wants a decision: a reason for
 * skipping stages (BR-1), or confirmation that a similar customer may be created (FR-2.6).
 * Resolves to the saved lead, or null when the user cancels; other errors are thrown.
 */
export const moveLeadToStage = async (id, stage, options = {}) => {
  try {
    return await changeLeadStage(id, stage, options);
  } catch (err) {
    if (isStageSkip(err) && !options.force) {
      const overrideReason = askOverrideReason();
      return overrideReason === null ? null : moveLeadToStage(id, stage, { ...options, force: true, overrideReason });
    }
    if (isDuplicateCustomer(err) && !options.confirmDuplicate) {
      return window.confirm(err.response.data.message) ? moveLeadToStage(id, stage, { ...options, confirmDuplicate: true }) : null;
    }
    throw err;
  }
};
